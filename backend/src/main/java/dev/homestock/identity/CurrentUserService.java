package dev.homestock.identity;

import dev.homestock.identity.application.port.out.AppUserRepository;
import dev.homestock.identity.domain.model.AppUser;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

/** Finds the user a token belongs to, and keeps name and email up to date with the token. */
@Service
public class CurrentUserService {
  /**
   * The name of a user whose token has none. Never the email or the subject: other members see it.
   */
  private static final String UNNAMED = "Unnamed user";

  private final AppUserRepository users;

  CurrentUserService(AppUserRepository users) {
    this.users = users;
  }

  /** Our id of the user of the current request. Only for requests that passed the token check. */
  public UUID currentUserId() {
    return fromToken(token()).id();
  }

  /** The token of the current request. Only for requests that passed the token check. */
  public static Jwt token() {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null && authentication.getPrincipal() instanceof Jwt token) {
      return token;
    }
    throw new IllegalStateException("No token in this request");
  }

  public AppUser fromToken(Jwt token) {
    // TokenRules has made sure that both exist.
    var issuer = Objects.requireNonNull(token.getIssuer(), "issuer").toString();
    var subject = Objects.requireNonNull(token.getSubject(), "subject");
    var email = token.getClaimAsString("email");
    var name = token.getClaimAsString("name");
    var displayName = name == null || name.isBlank() ? UNNAMED : name;
    return users.save(issuer, subject, displayName, email);
  }
}
