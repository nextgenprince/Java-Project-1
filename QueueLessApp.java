package Src;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public final class QueueLessApp {
    private static final String DEPARTMENT = "University Student Service Department";
    private static final DateTimeFormatter DATE_TIME =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final QueueService queue;
    private final JFrame window = new JFrame("Qless | " + DEPARTMENT);
    private final JComboBox<Ticket.Service> services =
        new JComboBox<>(Ticket.Service.values());
    private final JComboBox<String> filter =
        new JComboBox<>(new String[] {"All statuses", "WAITING", "CALLED", "SERVED", "NO_SHOW"});
    private final JLabel[] counterLabels = {new JLabel(), new JLabel()};
    private final JLabel summary = new JLabel();
    private final JLabel message = new JLabel("Choose a service and click Get Token.");

    private final DefaultTableModel model = new DefaultTableModel(
            new String[] {"Token", "Service", "Counter", "Status", "Issued", "Finished"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    private QueueLessApp(QueueService queue) {
        this.queue = queue;
    }

    private void showWindow() throws SQLException {
        JLabel heading = new JLabel(DEPARTMENT, SwingConstants.CENTER);
        heading.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));

        JPanel counters = new JPanel(new GridLayout(1, 2, 12, 0));
        for (Ticket.Service service : Ticket.Service.values()) {
            JLabel label = counterLabels[service.counter() - 1];
            label.setOpaque(true);
            label.setBackground(new Color(28, 52, 76));
            label.setForeground(Color.WHITE);
            label.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
            counters.add(label);
        }

        JButton issue = new JButton("Get Token");
        issue.addActionListener(event -> runAction(() -> {
            Ticket ticket = queue.joinQueue(selectedService());
            message.setText("Your token is " + ticket.code()
                + ". Watch Counter " + ticket.service().counter() + ".");
        }));

        JButton call = new JButton("Call Next");
        call.addActionListener(event -> runAction(() -> {
            queue.callNext(selectedService());
            message.setText("Called the next token for " + selectedService() + ".");
        }));

        JButton served = new JButton("Mark as Served");
        served.addActionListener(event -> runAction(() -> {
            queue.finish(selectedService(), Ticket.Status.SERVED);
            message.setText("Ticket marked as served.");
        }));

        JButton noShow = new JButton("Mark as No-show");
        noShow.addActionListener(event -> runAction(() -> {
            queue.finish(selectedService(), Ticket.Status.NO_SHOW);
            message.setText("Ticket marked as a no-show.");
        }));

        JButton export = new JButton("Export CSV");
        export.addActionListener(event -> runAction(this::exportCsv));
        filter.addActionListener(event -> runAction(() -> {}));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(new JLabel("Service"));
        actions.add(services);
        actions.add(issue);
        actions.add(call);
        actions.add(served);
        actions.add(noShow);

        JPanel top = new JPanel(new BorderLayout(0, 10));
        top.add(heading, BorderLayout.NORTH);
        top.add(counters, BorderLayout.CENTER);
        top.add(actions, BorderLayout.SOUTH);

        JTable table = new JTable(model);
        table.setRowHeight(25);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(true);

        JPanel historyControls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        historyControls.add(new JLabel("Show"));
        historyControls.add(filter);
        historyControls.add(export);

        JPanel history = new JPanel(new BorderLayout());
        history.add(historyControls, BorderLayout.NORTH);
        history.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel footer = new JPanel(new GridLayout(2, 1, 0, 4));
        footer.add(summary);
        footer.add(message);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        content.add(top, BorderLayout.NORTH);
        content.add(history, BorderLayout.CENTER);
        content.add(footer, BorderLayout.SOUTH);

        window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        window.setContentPane(content);
        window.setSize(950, 560);
        window.setLocationRelativeTo(null);
        refresh();
        window.setVisible(true);
    }

    private Ticket.Service selectedService() {
        return (Ticket.Service) services.getSelectedItem();
    }

    private void refresh() throws SQLException {
        List<Ticket> tickets = queue.tickets();
        String selectedFilter = (String) filter.getSelectedItem();
        model.setRowCount(0);

        int waiting = 0;
        int served = 0;
        int noShows = 0;

        for (Ticket.Service service : Ticket.Service.values()) {
            counterLabels[service.counter() - 1].setText(
                counterText(service, "Available", "Waiting for the next token."));
        }

        for (Ticket ticket : tickets) {
            switch (ticket.status()) {
                case WAITING -> waiting++;
                case SERVED -> served++;
                case NO_SHOW -> noShows++;
                case CALLED -> counterLabels[ticket.service().counter() - 1].setText(
                    counterText(ticket.service(), "Now Serving " + ticket.code(),
                                ticket.instructions()));
            }

            if ("All statuses".equals(selectedFilter)
                    || ticket.status().name().equals(selectedFilter)) {
                model.addRow(new Object[] {
                    ticket.code(), ticket.service(), ticket.service().counter(),
                    ticket.status(), formatTime(ticket.issuedAt()),
                    formatTime(ticket.finishedAt())
                });
            }
        }

        summary.setText("Waiting: " + waiting + "    |    Served: " + served
                        + "    |    No-shows: " + noShows);
    }

    private static String counterText(Ticket.Service service, String title,
                                      String detail) {
        return "<html>Counter " + service.counter() + " &nbsp; " + service
            + "<br><span style='font-size:18pt'><b>" + title + "</b></span>"
            + "<br>" + detail + "</html>";
    }

    private static String formatTime(LocalDateTime time) {
        return time == null ? "" : time.format(DATE_TIME);
    }

    private void exportCsv() throws SQLException, IOException {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new java.io.File("qless-history.csv"));
        if (chooser.showSaveDialog(window) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path path = chooser.getSelectedFile().toPath();
        if (Files.exists(path) && JOptionPane.showConfirmDialog(
                window, "Replace the existing file?", "Confirm Export",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }

        List<Ticket> tickets = queue.tickets();
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            writer.write("Token,Service,Counter,Status,Issued,Finished");
            writer.newLine();

            for (Ticket ticket : tickets) {
                writer.write(String.join(",",
                    csv(ticket.code()), csv(ticket.service().toString()),
                    csv(Integer.toString(ticket.service().counter())),
                    csv(ticket.status().name()), csv(formatTime(ticket.issuedAt())),
                    csv(formatTime(ticket.finishedAt()))
                ));
                writer.newLine();
            }
        }

        message.setText("Exported " + tickets.size() + " tickets to " + path.getFileName());
    }

    private static String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    @FunctionalInterface
    private interface QueueAction {
        void run() throws SQLException, QueueOperationException, IOException;
    }

    private void runAction(QueueAction action) {
        try {
            action.run();
            refresh();
        } catch (QueueOperationException ex) {
            message.setText(ex.getMessage());
        } catch (SQLException ex) {
            showError("Database error", ex);
        } catch (IOException ex) {
            showError("Export error", ex);
        }
    }

    private void showError(String title, Exception ex) {
        JOptionPane.showMessageDialog(window, ex.getMessage(), title,
                                      JOptionPane.ERROR_MESSAGE);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                TicketRepository repository = new JdbcTicketRepository("jdbc:h2:./qless");
                new QueueLessApp(new QueueService(repository)).showWindow();
            } catch (SQLException ex) {
                JOptionPane.showMessageDialog(null,
                    "Could not open the Qless database. Check that lib/h2.jar is "
                    + "on the Java classpath.\n\n" + ex.getMessage(),
                    "Qless startup error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
