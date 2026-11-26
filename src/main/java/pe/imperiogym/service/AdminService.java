package pe.imperiogym.service;

import java.util.*;
import org.springframework.stereotype.Service;
import pe.imperiogym.model.*;
import pe.imperiogym.repository.*;

@Service
public class AdminService {

    private final MemberRepository members;
    private final MembershipRepository memberships;
    private final PaymentOrderRepository orders;
    private final PortalService portal;

    public AdminService(
        MemberRepository members,
        MembershipRepository memberships,
        PaymentOrderRepository orders,
        PortalService portal
    ) {
        this.members = members;
        this.memberships = memberships;
        this.orders = orders;
        this.portal = portal;
    }

    public record Client(Member account, Membership membership, boolean active) {}

    public List<Client> clients(String search) {
        String q = search.trim().toLowerCase(Locale.ROOT);
        return members
            .findByRoleAndDeletedFalseOrderByNameAsc("MEMBER")
            .stream()
            .filter(m -> m.name.toLowerCase(Locale.ROOT).contains(q) || m.email.contains(q))
            .map(m -> {
                Membership membership = memberships.findByMemberId(m.id).orElse(null);
                return new Client(
                    m,
                    membership,
                    membership != null && membership.activeOn(portal.today())
                );
            })
            .toList();
    }

    public List<PaymentOrder> payments() {
        return orders.findAllByOrderByCreatedAtDesc();
    }

    public List<PaymentOrder> paymentsFor(String email) {
        return orders.findByMemberIdOrderByCreatedAtDesc(portal.member(email).id);
    }
}
