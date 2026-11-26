package pe.imperiogym.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import pe.imperiogym.repository.MemberRepository;

public class AccountStatusFilter extends OncePerRequestFilter {

    private final MemberRepository members;

    public AccountStatusFilter(MemberRepository members) {
        this.members = members;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain chain
    ) throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (
            auth != null &&
            auth.isAuthenticated() &&
            !(auth instanceof AnonymousAuthenticationToken)
        ) {
            var member = members.findByEmail(auth.getName());
            if (member.isEmpty() || !member.get().enabled || member.get().deleted) {
                SecurityContextHolder.clearContext();
                var session = request.getSession(false);
                if (session != null) session.invalidate();
                response.sendRedirect("/login?disabled");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
