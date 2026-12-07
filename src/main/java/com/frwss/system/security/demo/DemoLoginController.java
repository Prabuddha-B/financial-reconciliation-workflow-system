package com.frwss.system.security.demo;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.session.ConcurrentSessionControlAuthenticationStrategy;
import org.springframework.security.web.authentication.session.RegisterSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationException;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Creates a short-lived, restricted guest session without exposing a reusable password. */
@Controller
@ConditionalOnProperty(prefix = "frwss.demo", name = "enabled", havingValue = "true")
public class DemoLoginController {
    private final UserDetailsService users;
    private final ConcurrentSessionControlAuthenticationStrategy concurrency;
    private final RegisterSessionAuthenticationStrategy register;
    private final HttpSessionSecurityContextRepository contexts = new HttpSessionSecurityContextRepository();

    public DemoLoginController(UserDetailsService users, SessionRegistry sessions) {
        this.users = users;
        concurrency = new ConcurrentSessionControlAuthenticationStrategy(sessions);
        concurrency.setMaximumSessions(5);
        concurrency.setExceptionIfMaximumExceeded(true);
        register = new RegisterSessionAuthenticationStrategy(sessions);
    }

    @PostMapping("/demo/login")
    public synchronized String login(HttpServletRequest request, HttpServletResponse response,
                                     Authentication current, RedirectAttributes redirect) {
        // Never replace a signed-in evaluator or create another session for an existing visitor.
        if (current != null && current.isAuthenticated() && !(current instanceof AnonymousAuthenticationToken)) {
            return "redirect:/";
        }
        try {
            UserDetails demo = users.loadUserByUsername(DemoAccessPolicy.USERNAME);
            if (!demo.isEnabled() || demo.getAuthorities().size() != 1
                    || !DemoAccessPolicy.ROLE.equals(demo.getAuthorities().iterator().next().getAuthority())) {
                return unavailable(redirect);
            }
            var authentication = UsernamePasswordAuthenticationToken.authenticated(demo, null, demo.getAuthorities());
            authentication.eraseCredentials();
            concurrency.onAuthentication(authentication, request, response);
            request.getSession(true);
            request.changeSessionId();
            request.getSession().setMaxInactiveInterval(15 * 60);
            register.onAuthentication(authentication, request, response);
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            contexts.saveContext(context, request, response);
            return "redirect:/";
        } catch (UsernameNotFoundException | SessionAuthenticationException ex) {
            return unavailable(redirect);
        }
    }

    private String unavailable(RedirectAttributes redirect) {
        redirect.addFlashAttribute("alertType", "danger");
        redirect.addFlashAttribute("alertMessage", "The interactive demo is temporarily unavailable. Please try again later.");
        return "redirect:/login";
    }
}
