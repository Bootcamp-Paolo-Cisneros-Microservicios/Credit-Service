package com.bootcamp.credit_service.event.publisher;

import com.bootcamp.credit_service.config.KafkaTopicConfig;
import com.bootcamp.credit_service.event.dto.CreditUpdatedEvent;
import com.bootcamp.credit_service.model.document.Credit;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CreditEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public Completable publishCreditUpdated(Credit credit, boolean deleted) {
        CreditUpdatedEvent event = new CreditUpdatedEvent(
                credit.getId(), credit.getCustomerId(), credit.getOutStandingBalance(), credit.getDueDate(), deleted
        );

        return Single.defer(() -> Single.fromCompletionStage(
                kafkaTemplate.send(KafkaTopicConfig.CREDIT_UPDATED_TOPIC, credit.getId(), event)))
                .observeOn(Schedulers.io())
                .doOnSuccess(result -> log.info("Published CreditUpdatedEvent for credit {} (deleted={})",
                        credit.getId(), deleted))
                .doOnError(error -> log.error("Could not publish CreditUpdatedEvent for credit {}",
                        credit.getId(), error))
                .ignoreElement()
                .onErrorComplete();
    }
}
