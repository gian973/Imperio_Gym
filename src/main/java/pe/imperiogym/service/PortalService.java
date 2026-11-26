package pe.imperiogym.service;

import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import pe.imperiogym.dto.Forms;
import pe.imperiogym.model.FreezeRequest;
import pe.imperiogym.model.Member;
import pe.imperiogym.model.Membership;
import pe.imperiogym.model.Plan;
import pe.imperiogym.model.PurchaseIntent;
import pe.imperiogym.repository.FreezeRepository;
import pe.imperiogym.repository.IntentRepository;
import pe.imperiogym.repository.MemberRepository;
import pe.imperiogym.repository.MembershipRepository;
import pe.imperiogym.repository.PlanRepository;

@Service
public class PortalService {

    private final MemberRepository members;
    private final PlanRepository plans;
    private final MembershipRepository memberships;
    private final IntentRepository intents;
    private final FreezeRepository freezes;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final StorageService storage;

    public PortalService(
        MemberRepository members,
        PlanRepository plans,
        MembershipRepository memberships,
        IntentRepository intents,
        FreezeRepository freezes,
        PasswordEncoder passwords,
        Clock clock,
        StorageService storage
    ) {
        this.members = members;
        this.plans = plans;
        this.memberships = memberships;
        this.intents = intents;
        this.freezes = freezes;
        this.passwords = passwords;
        this.clock = clock;
        this.storage = storage;
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    @Transactional(readOnly = true)
    public List<Plan> listPlans() {
        return plans.findAllByOrderByMonthsAsc();
    }

    @Transactional(readOnly = true)
    public Optional<Membership> membershipFor(UUID memberId) {
        return memberships.findByMemberId(memberId);
    }

    @Transactional(readOnly = true)
    public List<PurchaseIntent> intentsFor(UUID memberId) {
        return intents.findByMemberIdOrderByCreatedAtDesc(memberId);
    }

    @Transactional(readOnly = true)
    public List<FreezeRequest> requestsFor(UUID memberId) {
        return freezes.findByMemberIdOrderByCreatedAtDesc(memberId);
    }

    public byte[] downloadDocument(String path) {
        return storage.download(path);
    }

    public Clock clock() {
        return clock;
    }

    public Member member(String email) {
        return members
            .findByEmail(email)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    public Plan plan(String id) {
        return plans
            .findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @Transactional
    public void register(Forms.Registration f) {
        String email = f.email().trim().toLowerCase(Locale.ROOT);
        if (members.findByEmail(email).isPresent()) throw new IllegalArgumentException(
            "No se pudo crear la cuenta con ese correo. Intenta iniciar sesión."
        );
        if (
            f.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
        ) throw new IllegalArgumentException(
            "La contraseña supera el límite de 72 bytes. Usa menos caracteres."
        );
        members.saveAndFlush(new Member(f.name().trim(), email, passwords.encode(f.password())));
    }

    @Transactional
    public boolean changePassword(String email, Forms.PasswordChange form) {
        Member member = members.lockById(member(email).id).orElseThrow();
        if (!passwords.matches(form.currentPassword(), member.passwordHash)) return false;
        member.passwordHash = passwords.encode(form.password());
        return true;
    }

    @Transactional
    public PurchaseIntent purchase(UUID memberId, String planId, String kind) {
        Member member = members.lockById(memberId).orElseThrow();
        if (!Set.of("COMPRA", "RENOVACION").contains(kind)) throw new IllegalArgumentException(
            "Operación no válida."
        );
        if (
            kind.equals("RENOVACION") && memberships.findByMemberId(memberId).isEmpty()
        ) throw new IllegalArgumentException(
            "Aún no tienes una membresía para renovar. Selecciona una compra."
        );
        Plan plan = plan(planId);
        return intents
            .findByMemberIdAndPlanIdAndKindAndStatus(memberId, planId, kind, "PENDIENTE_DE_PAGO")
            .orElseGet(() -> {
                PurchaseIntent intent = new PurchaseIntent();
                intent.member = member;
                intent.plan = plan;
                intent.amount = plan.price;
                intent.months = plan.months;
                intent.kind = kind;
                intent.createdAt = clock.instant();
                return intents.saveAndFlush(intent);
            });
    }

    @Transactional
    public FreezeRequest freeze(UUID memberId, Forms.Freeze f, MultipartFile file) {
        Member member = members.lockById(memberId).orElseThrow();
        Membership membership = memberships
            .findByMemberId(memberId)
            .filter(m -> m.activeOn(today()))
            .orElseThrow(() ->
                new IllegalArgumentException(
                    "Necesitas una membresía activa para solicitar un congelamiento."
                )
            );
        if (
            f.start().isBefore(today()) ||
            f.end().isBefore(f.start()) ||
            f.end().isAfter(membership.endsOn)
        ) throw new IllegalArgumentException(
            "El periodo debe comenzar hoy o después y estar dentro de tu vigencia."
        );
        boolean overlaps = freezes
            .findByMemberIdOrderByCreatedAtDesc(memberId)
            .stream()
            .anyMatch(
                r ->
                    !r.status.equals("RECHAZADA") &&
                    !r.startsOn.isAfter(f.end()) &&
                    !r.endsOn.isBefore(f.start())
            );
        if (overlaps) throw new IllegalArgumentException(
            "Ya existe una solicitud para parte de ese periodo."
        );
        FreezeRequest r = new FreezeRequest();
        r.member = member;
        r.membership = membership;
        r.kind = f.kind();
        r.startsOn = f.start();
        r.endsOn = f.end();
        r.reason = f.reason().trim();
        r.createdAt = clock.instant();
        if (file != null && !file.isEmpty()) {
            StorageService.Upload upload = storage.upload(memberId, r.id, file);
            r.filePath = upload.path();
            r.fileName = upload.name();
            r.fileType = upload.type();
            r.fileSize = upload.size();
            TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status != STATUS_COMMITTED) storage.deleteQuietly(upload.path());
                    }
                }
            );
        }
        return freezes.saveAndFlush(r);
    }

    @Transactional
    public void preferences(UUID id, Forms.Preferences f) {
        Member m = members.lockById(id).orElseThrow();
        String phone = f.phone() == null ? "" : f.phone().trim();
        if (
            f.whatsapp() && (!phone.matches("\\+51[0-9]{9}") || (!f.notice1() && !f.notice7()))
        ) throw new IllegalArgumentException(
            "Escribe un número +51 seguido de 9 dígitos y elige al menos un recordatorio."
        );
        m.whatsapp = f.whatsapp();
        m.phone = phone;
        m.notice1 = f.notice1();
        m.notice7 = f.notice7();
    }

    public FreezeRequest ownRequest(UUID id, UUID memberId) {
        return freezes
            .findByIdAndMemberId(id, memberId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
