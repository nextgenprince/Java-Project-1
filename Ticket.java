package Src;

import java.time.LocalDateTime;
import java.util.Locale;

public abstract class Ticket {
    public enum Service {
        ENQUIRIES("General Enquiries", "A", 1),
        DOCUMENTS("Document Collection", "B", 2);

        private final String label;
        private final String prefix;
        private final int counter;

        Service(String label, String prefix, int counter) {
            this.label = label;
            this.prefix = prefix;
            this.counter = counter;
        }

        public String prefix() {
            return prefix;
        }

        public int counter() {
            return counter;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum Status {
        WAITING, CALLED, SERVED, NO_SHOW
    }

    private final Service service;
    private final int number;
    private final Status status;
    private final LocalDateTime issuedAt;
    private final LocalDateTime finishedAt;

    protected Ticket(Service service, int number, Status status,
                     LocalDateTime issuedAt, LocalDateTime finishedAt) {
        this.service = service;
        this.number = number;
        this.status = status;
        this.issuedAt = issuedAt;
        this.finishedAt = finishedAt;
    }

    public Service service() {
        return service;
    }

    public Status status() {
        return status;
    }

    public LocalDateTime issuedAt() {
        return issuedAt;
    }

    public LocalDateTime finishedAt() {
        return finishedAt;
    }

    public String code() {
        return String.format(Locale.ROOT, "%s%03d", service.prefix(), number);
    }

    public abstract String instructions();
}

final class EnquiryTicket extends Ticket {
    EnquiryTicket(int number, Status status,
                  LocalDateTime issuedAt, LocalDateTime finishedAt) {
        super(Service.ENQUIRIES, number, status, issuedAt, finishedAt);
    }

    @Override
    public String instructions() {
        return "Go to Counter 1 for general enquiries.";
    }
}

final class DocumentTicket extends Ticket {
    DocumentTicket(int number, Status status,
                   LocalDateTime issuedAt, LocalDateTime finishedAt) {
        super(Service.DOCUMENTS, number, status, issuedAt, finishedAt);
    }

    @Override
    public String instructions() {
        return "Go to Counter 2 with your student ID.";
    }
}