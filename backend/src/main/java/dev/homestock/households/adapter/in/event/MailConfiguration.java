package dev.homestock.households.adapter.in.event;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * The threads that send emails. Each keeps a database connection while it waits for the mail
 * server. With a server that hangs, more of them would leave none for people's requests.
 */
@Configuration
class MailConfiguration {
  static final String MAIL_THREADS = "mailThreads";

  private static final int COUNT = 3;

  // Not a default candidate, so Spring Boot still creates its own executor for everything else.
  @Bean(name = MAIL_THREADS, defaultCandidate = false)
  ThreadPoolTaskExecutor mailThreads() {
    var threads = new ThreadPoolTaskExecutor();
    threads.setThreadNamePrefix("mail-");
    // The rest wait in a queue without a limit, and without a connection.
    threads.setCorePoolSize(COUNT);
    threads.setMaxPoolSize(COUNT);
    return threads;
  }
}
