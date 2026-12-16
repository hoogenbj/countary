/*
 * Copyright (c) 2023. Johan Hoogenboezem
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */

package hoogenbj.countary.app;

import com.google.inject.Inject;
import hoogenbj.countary.util.SearchQuery;
import hoogenbj.countary.model.*;
import hoogenbj.countary.util.ParseUtils;
import hoogenbj.countary.util.StatementParsers;
import hoogenbj.countary.util.StatementSorters;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.ComboBoxTableCell;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public class AccountsWorksheetController implements ControllerHelpers {
    @FXML
    private TableView<BudgetBalanceHolder> budgetTableView;
    @FXML
    private TableColumn<BudgetBalanceHolder, String> budgetNameColumn;
    @FXML
    private TableColumn<BudgetBalanceHolder, BigDecimal> budgetBalanceColumn;
    @FXML
    private TableColumn<BudgetBalanceHolder, Kind> kindColumn;
    @FXML
    private TableColumn<AccountHolder, StatementSorters> sortColumn;
    @FXML
    private TableColumn<AccountHolder, StatementParsers> statementColumn;
    @FXML
    private TableColumn<AccountHolder, String> nameColumn;
    @FXML
    private TableColumn<AccountHolder, BigDecimal> accountBalanceColumn;
    @FXML
    private TableColumn<AccountHolder, String> numberColumn;
    @FXML
    private TableColumn<AccountHolder, String> branchColumn;
    @FXML
    private TableColumn<AccountHolder, String> bankColumn;
    @FXML
    private TableColumn<AccountHolder, Account> tagColumn;
    @Inject
    private DataModel model;

    @Inject
    private UserInterface userInterface;

    @Inject
    private Settings settings;

    @FXML
    private TableView<AccountHolder> tableView;
    private FilteredList<AccountHolder> filteredList;
    private boolean searchingText;
    private ObservableList<AccountHolder> listOfAccounts;
    private Set<Long> accounts = Collections.emptySet();
    @FXML
    private ClearableTextField searchCriteria;

    public AccountsWorksheetController() {
    }

    public void initialize() {
        initControls();
        loadData();
        tableView.getItems().addListener((ListChangeListener<AccountHolder>) (c -> {
            c.next();
            final int size = tableView.getItems().size();
            // TODO: test this with a large enough number of rows.
            if (size > 0) {
                tableView.scrollTo(size - 1);
            }
        }));
        tableView.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldValue, newValue) -> {
            if (newValue != null && !newValue.equals(oldValue)) {
                try {
                    Map<Budget, BigDecimal> balances = model.calculateBudgetBalances(newValue.getAccount());
                    ObservableList<BudgetBalanceHolder> listOfBudgets = FXCollections.observableArrayList(balances
                            .entrySet().stream().map(entry ->
                                    new BudgetBalanceHolder(entry.getKey(), entry.getValue())).toList());
                    SortedList<BudgetBalanceHolder> sortedList = new SortedList<>(listOfBudgets, Comparator.comparing(BudgetBalanceHolder::getBudgetName).reversed());
                    budgetTableView.setItems(sortedList);
                } catch (SQLException e) {
                    throw new RuntimeException("Unable to load budgets", e);
                }
            }
        });
    }

    private void initControls() {
        nameColumn.setCellValueFactory(p -> p.getValue().nameProperty());
        nameColumn.setCellFactory(TextFieldTableCell.forTableColumn());
        numberColumn.setCellValueFactory(p -> p.getValue().numberProperty());
        numberColumn.setCellFactory(TextFieldTableCell.forTableColumn());
        branchColumn.setCellValueFactory(p -> p.getValue().branchProperty());
        branchColumn.setCellFactory(TextFieldTableCell.forTableColumn());
        bankColumn.setCellValueFactory(p -> p.getValue().bankProperty());
        bankColumn.setCellFactory(TextFieldTableCell.forTableColumn());
        accountBalanceColumn.setCellValueFactory(p -> p.getValue().balanceProperty());
        accountBalanceColumn.setCellFactory(this::makeBigDecimalCell);
        statementColumn.setCellFactory(ComboBoxTableCell.forTableColumn(this.makeStringConverterForStatementParsers(), StatementParsers.values()));
        statementColumn.setOnEditCommit(cell -> {
            Account account = cell.getRowValue().getAccount();
            settings.setAccountStatement(account.hashCode(), cell.getNewValue());
            cell.getRowValue().setStatementParser(cell.getNewValue());
        });
        statementColumn.setCellValueFactory(cell -> cell.getValue().statementParserProperty());
        tagColumn.setCellFactory(this::makeTag);
        tagColumn.setCellValueFactory(p -> p.getValue().accountProperty());
        sortColumn.setCellFactory(ComboBoxTableCell.forTableColumn(this.makeStringConverterForStatementSorters(), StatementSorters.values()));
        sortColumn.setOnEditCommit(cell -> {
            Account account = cell.getRowValue().getAccount();
            settings.setStatementSorter(account.hashCode(), cell.getNewValue());
            cell.getRowValue().setStatementSorter(cell.getNewValue());
        });
        sortColumn.setCellValueFactory(cell -> cell.getValue().statementSortersProperty());
        Platform.runLater(() -> searchCriteria.getParent().requestFocus());
        searchCriteria.textProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue != null && newValue.length() > 1 && !newValue.equals(oldValue)) {
                searchingText = true;
                doSearch(newValue);
                updatePredicate();
            } else {
                searchingText = false;
                accounts = Collections.emptySet();
                updatePredicate();
            }
        });
        budgetNameColumn.setCellValueFactory(p -> p.getValue().budgetNameProperty());
        kindColumn.setCellValueFactory(p -> p.getValue().kindProperty());
        budgetBalanceColumn.setCellValueFactory(p -> p.getValue().balanceProperty());
        budgetBalanceColumn.setCellFactory(this::makeBigDecimalCell);
    }

    private StringConverter<StatementParsers> makeStringConverterForStatementParsers() {
        return new StringConverter<>() {
            @Override
            public String toString(StatementParsers object) {
                if (object != null)
                    return object.description();
                else
                    return "";
            }

            @Override
            public StatementParsers fromString(String string) {
                return null;
            }
        };
    }

    private StringConverter<StatementSorters> makeStringConverterForStatementSorters() {
        return new StringConverter<>() {
            @Override
            public String toString(StatementSorters object) {
                if (object != null)
                    return object.getDescription();
                else
                    return "";
            }

            @Override
            public StatementSorters fromString(String string) {
                return null;
            }
        };
    }

    private TableCell<AccountHolder, Account> makeTag(TableColumn<AccountHolder, Account> column) {
        TableCell<AccountHolder, Account> cell = new TableCell<>() {
            @Override
            protected void updateItem(Account account, boolean empty) {
                super.updateItem(account, empty);
                this.setText(null);
                this.setGraphic(null);
                if (!empty && account != null) {
                    SVGPath tag = new SVGPath();
                    tag.setContent(AccountTag.svgPathContent);
                    tag.setFill(Color.web(account.tagColor()));
                    Tooltip tooltip = new Tooltip("Double-click to change");
                    Tooltip.install(tag, tooltip);
                    this.setGraphic(tag);
                }
            }
        };
        cell.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> makeTagEventHandler(cell, event));
        return cell;
    }

    private void makeTagEventHandler(TableCell<AccountHolder, Account> cell, MouseEvent event) {
        // The row that was double-clicked, which need not be the selected one; nothing for an empty row.
        AccountHolder accountHolder = cell.isEmpty() || cell.getTableRow() == null ? null : cell.getTableRow().getItem();
        if (event.getClickCount() > 1 && accountHolder != null) {
            String tagColor = accountHolder.getAccount().tagColor();
            ChangeColorDlgController dlg = ChangeColorDlgController.getInstance(CountaryApp.OWNER_WINDOW, Color.web(tagColor));
            dlg.showAndWait().ifPresent(color -> {
                Account newAccount;
                try {
                    newAccount = model.updateAccountTagColor(accountHolder.getAccount(), ParseUtils.toRGBCode(color));
                    accountHolder.setAccount(newAccount);
                } catch (SQLException e) {
                    throw new RuntimeException("Unable to update tag color for account", e);
                }
            });
        }
    }

    private void doSearch(String criteria) {
        try {
            accounts = model.searchAccounts(SearchQuery.prefix(criteria));
        } catch (SQLException e) {
            throw new RuntimeException("Unable to search accounts", e);
        }
    }

    private void updatePredicate() {
        filteredList.setPredicate(getPredicate());
    }

    private Predicate<? super AccountHolder> getPredicate() {
        return this::filterText;
    }

    private boolean filterText(AccountHolder holder) {
        if (!searchingText)
            return true;
        else
            return accounts.contains(holder.getId());
    }

    private void loadData() {
        try {
            listOfAccounts = FXCollections.observableArrayList(model.getAccounts().stream()
                    .map(account -> {
                        try {
                            BigDecimal balance = model.calculateAccountBalance(account);
                            return new AccountHolder(settings, account, balance, this::nameChanged,
                                    this::numberChanged, this::branchChanged, this::bankChanged);
                        } catch (SQLException e) {
                            throw new RuntimeException(e);
                        }
                    }).toList());
            filteredList = new FilteredList<>(listOfAccounts);
            SortedList<AccountHolder> sortedList = new SortedList<>(filteredList, Comparator.comparing(AccountHolder::getName).reversed());
            tableView.setItems(sortedList);
        } catch (SQLException e) {
            throw new RuntimeException("Unable to load budgets", e);
        }
    }

    private Account bankChanged(Account account, String s) {
        try {
            return model.updateAccountBank(account, s);
        } catch (SQLException e) {
            throw new RuntimeException("Unable to update bank name", e);
        }
    }

    private Account branchChanged(Account account, String s) {
        try {
            return model.updateAccountBranch(account, s);
        } catch (SQLException e) {
            throw new RuntimeException("Unable to update account branch", e);
        }
    }

    private Account numberChanged(Account account, String s) {
        try {
            return model.updateAccountNumber(account, s);
        } catch (SQLException e) {
            throw new RuntimeException("Unable to update account number", e);
        }
    }

    private Account nameChanged(Account account, String name) {
        try {
            return model.updateAccountName(account, name);
        } catch (SQLException e) {
            throw new RuntimeException("Unable to update account name", e);
        }
    }
}
