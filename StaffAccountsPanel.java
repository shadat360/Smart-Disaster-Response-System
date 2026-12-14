package gui;

import exceptions.InvalidInputException;
import exceptions.RecordNotFoundException;
import gui.components.RoundedPanel;
import gui.components.StyledButton;
import gui.components.Theme;
import gui.components.UIFactory;
import model.StaffUser;
import model.SuperAdmin;
import model.UserRole;
import service.AppServices;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * "Staff Accounts" tab of the System Owner dashboard.
 * Left: all Admin and Dispatcher accounts with Block / Unblock / Reset Password.
 * Right: a form to create a new staff account.
 */
public class StaffAccountsPanel extends JPanel {
    private static final String[] COLUMNS = {"User ID", "Full Name", "Role", "Mobile", "Email", "Status", "Created On"};
    private static final int STATUS_COL = 5;

    private final AppServices app;
    private final Theme theme;
    private final SuperAdmin owner;
    private final Runnable afterChange;          // tells the dashboard to update its numbers

    private DefaultTableModel model;
    private JTable table;
    private final List<StaffUser> rows = new ArrayList<>();
    private JLabel lblSelected;
    private StyledButton btnBlock;
    private StyledButton btnUnblock;
    private StyledButton btnReset;

    private JComboBox<UserRole> cmbRole;
    private JTextField txtName;
    private JTextField txtEmail;
    private JTextField txtMobile;
    private JPasswordField txtPassword;
    private JPasswordField txtConfirm;

    public StaffAccountsPanel(AppServices app, Theme theme, SuperAdmin owner, Runnable afterChange) {
        super(new BorderLayout(18, 0));
        this.app = app;
        this.theme = theme;
        this.owner = owner;
        this.afterChange = afterChange;
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(14, 0, 0, 0));
        add(createAccountList(), BorderLayout.CENTER);
        add(createAccountForm(), BorderLayout.EAST);
        refresh();
    }

    // ------------------------------------------------------------------
    //  Left: list of accounts
    // ------------------------------------------------------------------

    private JComponent createAccountList() {
        JPanel page = new JPanel(new BorderLayout(0, 12));
        page.setOpaque(false);

        model = new DefaultTableModel(COLUMNS, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(model);
        UIFactory.styleTable(table, theme);
        table.setDefaultRenderer(Object.class, new StatusRenderer());
        int[] widths = {75, 160, 95, 115, 190, 80, 160};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateButtons();
            }
        });
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        scroll.getViewport().setBackground(Color.WHITE);
        page.add(scroll, BorderLayout.CENTER);

        RoundedPanel actions = new RoundedPanel(new BorderLayout(12, 0));
        actions.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 12));
        lblSelected = UIFactory.label(" ", Theme.LABEL_FONT, Theme.MUTED_TEXT);
        actions.add(lblSelected, BorderLayout.CENTER);

        btnBlock = new StyledButton("Block", Theme.DANGER);
        btnUnblock = new StyledButton("Unblock", Theme.SUCCESS);
        btnReset = new StyledButton("Reset Password", Theme.NEUTRAL);
        btnBlock.setPreferredSize(new Dimension(100, 38));
        btnUnblock.setPreferredSize(new Dimension(110, 38));
        btnReset.setPreferredSize(new Dimension(160, 38));
        btnBlock.addActionListener(e -> handleBlock(true));
        btnUnblock.addActionListener(e -> handleBlock(false));
        btnReset.addActionListener(e -> handleResetPassword());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(btnReset);
        buttons.add(btnUnblock);
        buttons.add(btnBlock);
        actions.add(buttons, BorderLayout.EAST);
        page.add(actions, BorderLayout.SOUTH);
        return page;
    }

    // ------------------------------------------------------------------
    //  Right: create a new account
    // ------------------------------------------------------------------

    private JComponent createAccountForm() {
        RoundedPanel card = new RoundedPanel(null);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setStripColor(theme.getPrimary());
        card.setBorder(BorderFactory.createEmptyBorder(20, 20, 18, 20));
        card.setPreferredSize(new Dimension(310, 560));

        card.add(UIFactory.label("Create Staff Account", Theme.HEADING_FONT, theme.getDark()));
        card.add(Box.createVerticalStrut(14));

        cmbRole = new JComboBox<>(new UserRole[]{UserRole.ADMIN, UserRole.DISPATCHER});
        cmbRole.setFont(Theme.BODY_FONT);
        cmbRole.setBackground(Color.WHITE);
        UIFactory.fullWidth(cmbRole, 36);
        txtName = UIFactory.textField();
        txtEmail = UIFactory.textField();
        txtMobile = UIFactory.textField();
        txtPassword = UIFactory.passwordField();
        txtConfirm = UIFactory.passwordField();

        addField(card, "Role", cmbRole);
        addField(card, "Full Name", txtName);
        addField(card, "Email", txtEmail);
        addField(card, "Mobile Number (used for login)", txtMobile);
        addField(card, "Password (min 6 characters)", txtPassword);
        addField(card, "Confirm Password", txtConfirm);
        card.add(UIFactory.showPasswordBox(txtPassword, txtConfirm));
        card.add(Box.createVerticalStrut(12));

        StyledButton create = new StyledButton("Create Account", theme.getPrimary());
        UIFactory.fullWidth(create, 42);
        create.addActionListener(e -> handleCreate());
        card.add(create);
        return card;
    }

    private void addField(JPanel card, String label, JComponent input) {
        card.add(UIFactory.fieldLabel(label));
        card.add(Box.createVerticalStrut(4));
        card.add(input);
        card.add(Box.createVerticalStrut(10));
    }

    // ------------------------------------------------------------------
    //  Data
    // ------------------------------------------------------------------

    public void refresh() {
        String keepId = (getSelected() != null) ? getSelected().getUserId() : null;
        rows.clear();
        rows.addAll(app.users().getStaffAccounts());
        model.setRowCount(0);
        for (StaffUser u : rows) {
            model.addRow(new Object[]{
                u.getUserId(), u.getFullName(), u.getRole(), u.getMobileNumber(),
                u.getEmail(), u.getStatus(), u.getCreatedAt()
            });
        }
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).getUserId().equals(keepId)) {
                table.setRowSelectionInterval(i, i);
            }
        }
        updateButtons();
    }

    private StaffUser getSelected() {
        int row = (table == null) ? -1 : table.getSelectedRow();
        return (row >= 0 && row < rows.size()) ? rows.get(row) : null;
    }

    private void updateButtons() {
        StaffUser u = getSelected();
        btnBlock.setEnabled(u != null && !u.isBlocked());
        btnUnblock.setEnabled(u != null && u.isBlocked());
        btnReset.setEnabled(u != null);
        if (u == null) {
            lblSelected.setText(rows.isEmpty() ? "No staff accounts yet - create one with the form."
                    : "Select an account from the table.");
        } else {
            lblSelected.setText("Selected: " + u.getFullName() + " (" + u.getRole() + ", " + u.getStatus() + ")");
        }
    }

    // ------------------------------------------------------------------
    //  Events
    // ------------------------------------------------------------------

    private void handleCreate() {
        try {
            StaffUser user = app.users().createStaffAccount(owner, (UserRole) cmbRole.getSelectedItem(),
                    txtName.getText(), txtEmail.getText(), txtMobile.getText(),
                    new String(txtPassword.getPassword()), new String(txtConfirm.getPassword()));
            txtName.setText("");
            txtEmail.setText("");
            txtMobile.setText("");
            txtPassword.setText("");
            txtConfirm.setText("");
            afterChange.run();
            message("Account Created", user.getRole() + " account created for " + user.getFullName()
                    + " (" + user.getUserId() + ").\n\nLogin mobile: " + user.getMobileNumber()
                    + "\nGive the password to this person.", JOptionPane.INFORMATION_MESSAGE);
        } catch (InvalidInputException ex) {
            message("Please check", ex.getMessage(), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleBlock(boolean block) {
        StaffUser u = getSelected();
        if (u == null) {
            return;
        }
        String question = block
                ? "Block " + u.getFullName() + "? This person will not be able to log in."
                : "Unblock " + u.getFullName() + "? This person will be able to log in again.";
        if (JOptionPane.showConfirmDialog(this, question, block ? "Block Account" : "Unblock Account",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            if (block) {
                app.users().blockAccount(owner, u.getUserId());
            } else {
                app.users().unblockAccount(owner, u.getUserId());
            }
            afterChange.run();
        } catch (InvalidInputException | RecordNotFoundException ex) {
            message("Please check", ex.getMessage(), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleResetPassword() {
        StaffUser u = getSelected();
        if (u == null) {
            return;
        }
        JPasswordField newPass = UIFactory.passwordField();
        JPasswordField confirm = UIFactory.passwordField();
        JPanel form = new JPanel(new GridLayout(4, 1, 0, 4));
        form.add(new JLabel("New password (min 6 characters):"));
        form.add(newPass);
        form.add(new JLabel("Confirm new password:"));
        form.add(confirm);
        int answer = JOptionPane.showConfirmDialog(this, form, "Reset Password - " + u.getFullName(),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        try {
            app.users().resetPassword(owner, u.getUserId(), new String(newPass.getPassword()),
                    new String(confirm.getPassword()));
            afterChange.run();
            message("Password Reset", "The password of " + u.getFullName() + " was changed.",
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (InvalidInputException | RecordNotFoundException ex) {
            message("Please check", ex.getMessage(), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void message(String title, String text, int type) {
        JOptionPane.showMessageDialog(this, text, title, type);
    }

    /** Green "Active", red "Blocked", striped rows. */
    private static class StatusRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, isSelected, false, row, column);
            setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
            setFont(Theme.BODY_FONT);
            setForeground(Theme.TEXT);
            if (!isSelected) {
                setBackground(row % 2 == 0 ? Color.WHITE : new Color(248, 249, 252));
            }
            if (column == STATUS_COL) {
                setFont(new Font(Theme.FONT_NAME, Font.BOLD, 13));
                setForeground("Active".equals(String.valueOf(value)) ? Theme.SUCCESS : Theme.DANGER);
            }
            return this;
        }
    }
}
