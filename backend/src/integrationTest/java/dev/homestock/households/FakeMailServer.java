package dev.homestock.households;

import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Pattern;
import org.springframework.mail.MailSendException;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;

/** Keeps emails instead of sending them, and refuses those to an address as long as asked. */
class FakeMailServer implements MailSender {
  private static final Pattern TOKEN = Pattern.compile("/invitation#token=([A-Za-z0-9_-]+)");

  private final Queue<SimpleMailMessage> delivered = new ConcurrentLinkedQueue<>();
  private final Queue<SimpleMailMessage> refused = new ConcurrentLinkedQueue<>();
  private final Set<String> refusing = ConcurrentHashMap.newKeySet();

  @Override
  public void send(SimpleMailMessage... messages) {
    for (var message : messages) {
      if (refusing.contains(recipient(message))) {
        refused.add(message);
        // Real mail servers repeat the address, and some the text.
        throw new MailSendException("550 <" + recipient(message) + "> " + message.getText());
      }
      delivered.add(message);
    }
  }

  void refuse(String address) {
    refusing.add(address);
  }

  void acceptAgain(String address) {
    refusing.remove(address);
  }

  List<SimpleMailMessage> deliveredTo(String address) {
    return delivered.stream().filter(m -> recipient(m).equals(address)).toList();
  }

  List<SimpleMailMessage> refusedTo(String address) {
    return refused.stream().filter(m -> recipient(m).equals(address)).toList();
  }

  static String token(SimpleMailMessage message) {
    var matcher = TOKEN.matcher(Objects.requireNonNull(message.getText()));
    if (!matcher.find()) {
      throw new AssertionError("No link in the email");
    }
    return matcher.group(1);
  }

  private static String recipient(SimpleMailMessage message) {
    return Objects.requireNonNull(message.getTo())[0];
  }
}
