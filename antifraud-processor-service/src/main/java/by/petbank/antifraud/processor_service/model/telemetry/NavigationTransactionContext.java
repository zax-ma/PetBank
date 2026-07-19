package by.petbank.antifraud.processor_service.model.telemetry;

public record NavigationTransactionContext(
        String currentScreenId,           // Идентификатор текущего экрана (например, "CARD_TO_CARD_TRANSFER")
        String previousScreenId,          // С какого экрана пользователь перешел
        String userJourneyFlowId         // Идентификатор целевого сценария (например, "LOAN_APPLICATION_FLOW")
) {
}
