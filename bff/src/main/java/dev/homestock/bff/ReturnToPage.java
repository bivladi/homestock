package dev.homestock.bff;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

/**
 * After sign-in, the user returns to the page they came from (spec 2.1). The web app names it as
 * {@code returnTo}. Only a path on this site is accepted, so a link cannot send a signed-in user to
 * another site.
 */
class ReturnToPage implements AuthenticationSuccessHandler {
  static final String SESSION_ATTRIBUTE = ReturnToPage.class.getName();
  static final String PARAMETER = "returnTo";

  /** One slash, then no slash or backslash; only printable characters, no percent-escaped slash. */
  private static final Pattern SAFE = Pattern.compile("/(?![/\\\\])[\\x21-\\x7E]*");

  private static final Pattern ESCAPED_SLASH = Pattern.compile("(?i)%(2f|5c)");

  static String safePath(@Nullable String returnTo) {
    if (returnTo == null
        || !SAFE.matcher(returnTo).matches()
        || ESCAPED_SLASH.matcher(returnTo).find()) {
      return "/";
    }
    return returnTo;
  }

  /** Called when a sign-in starts. */
  static void remember(HttpServletRequest request) {
    request.getSession().setAttribute(SESSION_ATTRIBUTE, safePath(request.getParameter(PARAMETER)));
  }

  @Override
  public void onAuthenticationSuccess(
      HttpServletRequest request, HttpServletResponse response, Authentication authentication)
      throws IOException {
    var session = request.getSession(false);
    var page = session == null ? null : (String) session.getAttribute(SESSION_ATTRIBUTE);
    if (session != null) {
      session.removeAttribute(SESSION_ATTRIBUTE);
    }
    response.sendRedirect(safePath(page));
  }
}
