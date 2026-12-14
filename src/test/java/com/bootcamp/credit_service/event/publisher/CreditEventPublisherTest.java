package com.bootcamp.credit_service.event.publisher;

import com.bootcamp.credit_service.config.KafkaTopicConfig;
import com.bootcamp.credit_service.event.dto.CreditUpdatedEvent;
import com.bootcamp.credit_service.model.document.Credit;
import com.bootcamp.credit_service.model.enums.CreditType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditEventPublisherTest {

    private static final String CREDIT_ID = "credit-1";
    private static final String CUSTOMER_ID = "customer-1";
    private static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 15);

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private SendResult<String, Object> sendResult;

    @InjectMocks
    private CreditEventPublisher creditEventPublisher;

    @Captor
    private ArgumentCaptor<Object> eventCaptor;

    @Test
    void publishCreditUpdated_whenSendSucceeds_sendsEventKeyedByCreditIdAndCompletes() {
        when(kafkaTemplate.send(eq(KafkaTopicConfig.CREDIT_UPDATED_TOPIC), eq(CREDIT_ID), any()))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        creditEventPublisher.publishCreditUpdated(credit(), false)
                .test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertComplete()
                .assertNoErrors();

        verify(kafkaTemplate).send(eq(KafkaTopicConfig.CREDIT_UPDATED_TOPIC), eq(CREDIT_ID), eventCaptor.capture());
        assertThat(eventCaptor.getValue()).isEqualTo(
                new CreditUpdatedEvent(CREDIT_ID, CUSTOMER_ID, new BigDecimal("250.00"), DUE_DATE, false));
    }

    @Test
    void publishCreditUpdated_whenCreditIsDeleted_sendsEventWithDeletedFlag() {
        when(kafkaTemplate.send(eq(KafkaTopicConfig.CREDIT_UPDATED_TOPIC), eq(CREDIT_ID), any()))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        creditEventPublisher.publishCreditUpdated(credit(), true)
                .test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertComplete()
                .assertNoErrors();

        verify(kafkaTemplate).send(eq(KafkaTopicConfig.CREDIT_UPDATED_TOPIC), eq(CREDIT_ID), eventCaptor.capture());
        assertThat(eventCaptor.getValue())
                .isInstanceOfSatisfying(CreditUpdatedEvent.class, event -> assertThat(event.deleted()).isTrue());
    }

    @Test
    void publishCreditUpdated_whenSendCompletes_continuesOnIoScheduler() {
        AtomicReference<String> completionThread = new AtomicReference<>();
        when(kafkaTemplate.send(eq(KafkaTopicConfig.CREDIT_UPDATED_TOPIC), eq(CREDIT_ID), any()))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        creditEventPublisher.publishCreditUpdated(credit(), false)
                .doOnComplete(() -> completionThread.set(Thread.currentThread().getName()))
                .test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertComplete();

        assertThat(completionThread.get()).startsWith("RxCachedThreadScheduler");
    }

    @Test
    void publishCreditUpdated_whenSendFails_swallowsErrorAndCompletes() {
        when(kafkaTemplate.send(eq(KafkaTopicConfig.CREDIT_UPDATED_TOPIC), eq(CREDIT_ID), any()))
                .thenReturn(CompletableFuture.failedFuture(new KafkaException("Broker not available")));

        creditEventPublisher.publishCreditUpdated(credit(), false)
                .test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertComplete()
                .assertNoErrors();
    }

    @Test
    void publishCreditUpdated_whenSendThrowsSynchronously_swallowsErrorAndCompletes() {
        when(kafkaTemplate.send(eq(KafkaTopicConfig.CREDIT_UPDATED_TOPIC), eq(CREDIT_ID), any()))
                .thenThrow(new KafkaException("Serialization failed"));

        creditEventPublisher.publishCreditUpdated(credit(), false)
                .test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertComplete()
                .assertNoErrors();
    }

    @Test
    void publishCreditUpdated_whenNotSubscribed_doesNotSend() {
        creditEventPublisher.publishCreditUpdated(credit(), false);

        verifyNoInteractions(kafkaTemplate);
    }

    private static Credit credit() {
        return Credit.builder()
                .id(CREDIT_ID)
                .customerId(CUSTOMER_ID)
                .creditType(CreditType.CREDIT_CARD)
                .creditLimit(new BigDecimal("1000.00"))
                .outStandingBalance(new BigDecimal("250.00"))
                .dueDate(DUE_DATE)
                .build();
    }
}
