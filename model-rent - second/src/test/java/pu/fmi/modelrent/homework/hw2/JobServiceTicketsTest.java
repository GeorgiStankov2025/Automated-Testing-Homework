package pu.fmi.modelrent.homework.hw2;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import pu.fmi.modelrent.exception.ModelRentException;
import pu.fmi.modelrent.external.BillingService;
import pu.fmi.modelrent.external.NotificationService;
import pu.fmi.modelrent.external.PaymentDeclinedException;
import pu.fmi.modelrent.model.Client;
import pu.fmi.modelrent.model.Job;
import pu.fmi.modelrent.model.enums.JobStatus;
import pu.fmi.modelrent.model.enums.Role;
import pu.fmi.modelrent.repository.ModelRepository;
import pu.fmi.modelrent.service.JobService;
import pu.fmi.modelrent.service.PriceCalculator;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Домашна работа 2: Поддръжката на ModelRent.
 *
 * <p>Всички тестове от домашното се пишат в този клас. Полетата, анотациите, {@code @BeforeEach} и
 * помощните методи ги добавяте вие. Пример за тест към тикет: {@link TicketExampleTest}.
 */
class JobServiceTicketsTest {

  private NotificationService notificationService;
  private BillingService billingService;
  private JobService jobService;

  @BeforeEach
  void setUp() {
    notificationService = mock(NotificationService.class);
    billingService = mock(BillingService.class);

    jobService =
            new JobService(
                    new ModelRepository(),
                    new PriceCalculator(),
                    notificationService,
                    billingService
            );
  }

  /*
    Тестът не работеше, защото в JobService се подаваха реалните инстанции на
     NotificationService и BillingService. Липсата на изолация остави теста уязвим за
     натоварване с реални операции извън неговия scope.
     При изпълнение на 50 такива теста не се отразява реалното състояние на SUT.
     */

  @RepeatedTest(value = 50, name = "Опит {currentRepetition} от {totalRepetitions}")
  @Execution(ExecutionMode.CONCURRENT)
  void completeJobTest() {

    Client ana = new Client("Ана", Role.STUDENT);

    Job job = jobService.submitJob(ana, "maritsa-small-1", 10_000);

    jobService.startJob(job.getId());

    jobService.completeJob(job.getId());

    assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
  }

  // ==================== Част 2. Пощенската кутия: основателно или не? ====================

  // Тикет #101 НЕОСНОВАТЕЛНО - Задачата не се прекъсва и моделът е зает, но токени не са изразходвани.
  @Test
  void jobIsRunningWhilePaymentIsDeclined() {

    Client ana = new Client("Ана", Role.STUDENT);

    Job job = jobService.submitJob(ana, "maritsa-small-1", 10_000);
    jobService.startJob(job.getId());

    doThrow(new PaymentDeclinedException("Card declined."))
            .when(billingService).charge(any(Client.class), any(BigDecimal.class));

    assertThatThrownBy(() -> jobService.completeJob(job.getId()))
            .isExactlyInstanceOf(ModelRentException.class)
            .hasMessage("Payment declined");

    assertThat(job.getModel().isBusy()).isTrue();
    assertThat(ana.getUsedTokensThisMonth()).isEqualByComparingTo(0L);
    assertThat(job.getStatus()).isEqualTo(JobStatus.RUNNING);

    verify(billingService).charge(eq(ana), any(BigDecimal.class));
    verifyNoMoreInteractions(billingService);
    verifyNoInteractions(notificationService);
  }

  // Тикет #102 - НЕОСНОВАТЕЛНО - Няма опит за плащане. Не е викан метод от BillingService.

  @Test
  void jobWithOneTokenShouldNotBeCharged() {

    Client maria = new Client("Мария", Role.PHD);

    Job job = jobService.submitJob(maria, "maritsa-small-1", 1);
    jobService.startJob(job.getId());
    jobService.completeJob(job.getId());

    assertThat(job.getPrice()).isEqualByComparingTo("0.00");
    assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);

    verifyNoInteractions(billingService);
    verify(notificationService).send(eq(maria), any(String.class));
  }

  // Тикет #103 НЕОСНОВАТЕЛНО - Задачата е приключила, въпреки че мейлът не е изпратен.

  @Test
  void completedJobShouldSendEmail() {
    Client georgi = new Client("Georgi", Role.PARTNER);

    Job job = jobService.submitJob(georgi, "maritsa-small-1", 10_000);
    jobService.startJob(job.getId());

    doThrow(new RuntimeException()).when(notificationService).send(any(Client.class), any(String.class));

    assertThatCode(() -> jobService.completeJob(job.getId())).doesNotThrowAnyException();

    assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
    assertThat(georgi.getUsedTokensThisMonth()).isGreaterThan(0L);
    assertThat(job.getModel().isBusy()).isFalse();
    assertThat(job.getPrice()).isEqualByComparingTo("1.00");

    verify(notificationService).send(eq(georgi), any(String.class));
    verify(billingService).charge(eq(georgi), any(BigDecimal.class));
  }


  // Тикет #104 - НЕОСНОВАТЕЛНО. Потребителят е таксуван веднъж при приключване на задачата и не са използвани
  // повече от предвидените за задачата токени.

  @Test
  void testThatReopenedTasksAreNotChargedTwiceOnFailure() {
    Client ana = new Client("Ана", Role.STUDENT);

    Job job = jobService.submitJob(ana, "maritsa-small-1", 10_000);
    jobService.startJob(job.getId());

    doThrow(new PaymentDeclinedException("Card declined"))
            .when(billingService).charge(any(Client.class), any(BigDecimal.class));

    assertThatThrownBy(() -> jobService.completeJob(job.getId()))
            .isExactlyInstanceOf(ModelRentException.class)
            .hasMessage("Payment declined");

    assertThat(ana.getUsedTokensThisMonth()).isEqualByComparingTo(0L);

    doNothing().when(billingService).charge(any(Client.class), any(BigDecimal.class));

    Job jobFinal = jobService.completeJob(job.getId());


    assertThat(ana.getUsedTokensThisMonth()).isEqualByComparingTo(10_000L);
    assertThat(jobFinal.getPrice()).isEqualByComparingTo("0.50");

    assertThat(jobFinal.getStatus()).isEqualTo(JobStatus.COMPLETED);
    assertThat(jobFinal.getModel().isBusy()).isFalse();

    verify(billingService, times(2)).charge(eq(ana), any(BigDecimal.class));
    verifyNoMoreInteractions(billingService);
    verify(notificationService).send(eq(ana), any(String.class));
  }


  // Тикет #105 - ОСНОВАТЕЛНО. Наистина към изразходваните токени е добавен 1.

  @Test
  void taskWithOneTokenAddsToUsedTokens() {
    Client maria = new Client("maria", Role.PHD);

    Job job = jobService.submitJob(maria, "maritsa-small-1", 1);
    jobService.startJob(job.getId());
    jobService.completeJob(job.getId());

    assertThat(job.getPrice()).isEqualByComparingTo("0.00");
    assertThat(job.getStatus()).isEqualTo(JobStatus.COMPLETED);
    assertThat(maria.getUsedTokensThisMonth()).isEqualByComparingTo(1L);

    verifyNoInteractions(billingService);
    verify(notificationService).send(eq(maria), any(String.class));
  }
}
