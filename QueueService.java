package Src;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

interface TicketRepository {
    Ticket issue(Ticket.Service service) throws SQLException;
    List<Ticket> findAll() throws SQLException;

    boolean changeStatus(Ticket.Service service, Ticket.Status from,
                         Ticket.Status to) throws SQLException;
}

final class JdbcTicketRepository implements TicketRepository {
    private final String url;

    JdbcTicketRepository(String url) throws SQLException {
        this.url = url;

        try (Connection connection = open();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE IF NOT EXISTS tickets (
                    service VARCHAR(20) NOT NULL,
                    token_number INT NOT NULL,
                    status VARCHAR(12) NOT NULL,
                    issued_at TIMESTAMP NOT NULL,
                    finished_at TIMESTAMP,
                    PRIMARY KEY (service, token_number)
                )
                """);
        }
    }

    private Connection open() throws SQLException {
        return DriverManager.getConnection(url, "sa", "");
    }

    @Override
    public Ticket issue(Ticket.Service service) throws SQLException {
        String nextNumberSql = """
            SELECT COALESCE(MAX(token_number), 0) + 1
            FROM tickets WHERE service = ?
            """;
        String insertSql = """
            INSERT INTO tickets (service, token_number, status, issued_at)
            VALUES (?, ?, ?, ?)
            """;

        try (Connection connection = open();
             PreparedStatement next = connection.prepareStatement(nextNumberSql);
             PreparedStatement insert = connection.prepareStatement(insertSql)) {
            next.setString(1, service.name());

            int number;
            try (ResultSet rows = next.executeQuery()) {
                rows.next();
                number = rows.getInt(1);
            }

            LocalDateTime issuedAt = LocalDateTime.now().withNano(0);
            insert.setString(1, service.name());
            insert.setInt(2, number);
            insert.setString(3, Ticket.Status.WAITING.name());
            insert.setObject(4, issuedAt);
            insert.executeUpdate();

            return makeTicket(service, number, Ticket.Status.WAITING,
                              issuedAt, null);
        }
    }

    @Override
    public List<Ticket> findAll() throws SQLException {
        List<Ticket> tickets = new ArrayList<>();
        String sql = """
            SELECT service, token_number, status, issued_at, finished_at
            FROM tickets
            ORDER BY issued_at, service, token_number
            """;

        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement(sql);
             ResultSet rows = query.executeQuery()) {
            while (rows.next()) {
                tickets.add(makeTicket(
                    Ticket.Service.valueOf(rows.getString("service")),
                    rows.getInt("token_number"),
                    Ticket.Status.valueOf(rows.getString("status")),
                    rows.getObject("issued_at", LocalDateTime.class),
                    rows.getObject("finished_at", LocalDateTime.class)
                ));
            }
        }
        return tickets;
    }

    @Override
    public boolean changeStatus(Ticket.Service service, Ticket.Status from,
                                Ticket.Status to) throws SQLException {
        String sql = """
            UPDATE tickets
            SET status = ?, finished_at = ?
            WHERE service = ? AND status = ?
              AND token_number = (
                  SELECT MIN(token_number) FROM tickets
                  WHERE service = ? AND status = ?
              )
            """;

        try (Connection connection = open();
             PreparedStatement update = connection.prepareStatement(sql)) {
            update.setString(1, to.name());
            if (to == Ticket.Status.CALLED) {
                update.setNull(2, java.sql.Types.TIMESTAMP);
            } else {
                update.setObject(2, LocalDateTime.now().withNano(0));
            }
            update.setString(3, service.name());
            update.setString(4, from.name());
            update.setString(5, service.name());
            update.setString(6, from.name());
            return update.executeUpdate() == 1;
        }
    }

    private Ticket makeTicket(Ticket.Service service, int number,
                              Ticket.Status status, LocalDateTime issuedAt,
                              LocalDateTime finishedAt) {
        return switch (service) {
            case ENQUIRIES -> new EnquiryTicket(number, status, issuedAt, finishedAt);
            case DOCUMENTS -> new DocumentTicket(number, status, issuedAt, finishedAt);
        };
    }
}

final class QueueOperationException extends Exception {
    QueueOperationException(String message) {
        super(message);
    }
}

public final class QueueService {
    private final TicketRepository repository;

    public QueueService(TicketRepository repository) {
        this.repository = repository;
    }

    public Ticket joinQueue(Ticket.Service service) throws SQLException {
        return repository.issue(service);
    }

    public List<Ticket> tickets() throws SQLException {
        return repository.findAll();
    }

    public void callNext(Ticket.Service service)
            throws SQLException, QueueOperationException {
        boolean counterBusy = tickets().stream().anyMatch(ticket ->
            ticket.service() == service && ticket.status() == Ticket.Status.CALLED);

        if (counterBusy) {
            throw new QueueOperationException(
                "Finish the current ticket or mark it as a no-show first.");
        }

        if (!repository.changeStatus(service, Ticket.Status.WAITING,
                                     Ticket.Status.CALLED)) {
            throw new QueueOperationException("No tickets are waiting for this service.");
        }
    }

    public void finish(Ticket.Service service, Ticket.Status result)
            throws SQLException, QueueOperationException {
        if (result != Ticket.Status.SERVED && result != Ticket.Status.NO_SHOW) {
            throw new QueueOperationException("Choose Served or No-show.");
        }

        if (!repository.changeStatus(service, Ticket.Status.CALLED, result)) {
            throw new QueueOperationException("Call a ticket at this counter first.");
        }
    }
}