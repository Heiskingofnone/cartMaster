package org.example.sriptor.controllers;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.chart.AreaChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.util.converter.NumberStringConverter;
import org.example.sriptor.dto.kpiSummaryDTO;
import org.example.sriptor.dto.TopSellerDTO;
import org.example.sriptor.services.AnalyticsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;


public class dashboardController {
    private static final Logger logger = LoggerFactory.getLogger(dashboardController.class);

    @FXML
    private Label revenue;
    @FXML private Label revenueTitle;
    @FXML private Label transactions;
    @FXML private Label transactionsTitle;
    @FXML private Label netProfit;
    @FXML private Label supplierDues;
    @FXML private VBox profitCard;
    @FXML private Button refreshButton;
    @FXML private ComboBox<AnalyticsService.TimePeriod> periodComboBox;

    @FXML private AreaChart<String, Number> revenueChart;
    @FXML private VBox topSellersChart;
    @FXML private Label topSellersEmpty;
    private boolean managerMode;

    public void setManagerMode(boolean managerMode) {
        this.managerMode = managerMode;
    }

    public void initialize() throws SQLException {
        logger.debug("Initializing analytics dashboard");
        if (managerMode) {
            profitCard.setVisible(false);
            profitCard.setManaged(false);
        }
        NumberAxis revenueAxis = (NumberAxis) revenueChart.getYAxis();
        revenueAxis.setTickLabelFormatter(new NumberStringConverter("#,##0.##") {
            @Override
            public String toString(Number value) {
                if (value == null || value.doubleValue() == 0) {
                    return "";
                }
                return super.toString(value);
            }
        });
        periodComboBox.setItems(FXCollections.observableArrayList(AnalyticsService.TimePeriod.values()));
        periodComboBox.setValue(AnalyticsService.TimePeriod.DAILY);
        updatePeriodLabels(AnalyticsService.TimePeriod.DAILY);
        AnalyticsService analyticsService = new AnalyticsService();
        kpiSummaryDTO kpiSummaryDTO = analyticsService.summaryFor(AnalyticsService.TimePeriod.DAILY);
        revenue.setText(formatAmount(kpiSummaryDTO.getDailyRevenue()));
        transactions.setText(String.valueOf(kpiSummaryDTO.getTransactionCount()));
        netProfit.setText(formatAmount(kpiSummaryDTO.getEstimatedProfit()));
        supplierDues.setText("0.00");//TODO: Connect Supplier dues to figures that represents it
        refreshCharts(analyticsService, AnalyticsService.TimePeriod.DAILY);
        periodComboBox.valueProperty().addListener((observable, previousPeriod, selectedPeriod) -> {
            if (selectedPeriod == null || selectedPeriod == previousPeriod) {
                return;
            }
            try {
                refreshDashboard(selectedPeriod);
            } catch (SQLException e) {
                logger.error("Failed to refresh analytics for {}", selectedPeriod, e);
                throw new RuntimeException("Failed to refresh analytics for " + selectedPeriod, e);
            }
        });
        logger.info("Analytics dashboard initialized");
    }

    @FXML public void refreshFilter() throws SQLException {
        AnalyticsService.TimePeriod period = periodComboBox.getValue();
        if (period == null) {
            logger.warn("Ignoring analytics refresh because no time period is selected");
            return;
        }
        refreshDashboard(period);
    }

    private void refreshDashboard(AnalyticsService.TimePeriod period) throws SQLException {
        AnalyticsService analyticsService = new AnalyticsService();
        kpiSummaryDTO kpiSummaryDTO = analyticsService.summaryFor(period);
        revenue.setText(formatAmount(kpiSummaryDTO.getDailyRevenue()));
        transactions.setText(String.valueOf(kpiSummaryDTO.getTransactionCount()));
        netProfit.setText(formatAmount(kpiSummaryDTO.getEstimatedProfit()));
        updatePeriodLabels(period);
        refreshCharts(analyticsService, period);
        logger.debug("Refreshed analytics dashboard for {}", period);
    }

    private void updatePeriodLabels(AnalyticsService.TimePeriod period) {
        String periodDescription = switch (period) {
            case DAILY -> "Today's";
            case WEEKLY -> "This Week's";
            case MONTHLY -> "This Month's";
        };
        revenueTitle.setText(periodDescription + " Revenue");
        transactionsTitle.setText(periodDescription + " Transactions");
    }

    private String formatAmount(double amount) {
        return String.format(Locale.US, "%,.2f", amount);
    }

    private void refreshCharts(AnalyticsService analyticsService, AnalyticsService.TimePeriod period)
            throws SQLException {
        updateRevenueChart(analyticsService, period);
        updateTopSellersChart(analyticsService, period);
    }

    private void updateRevenueChart(AnalyticsService analyticsService, AnalyticsService.TimePeriod period)
            throws SQLException {
        XYChart.Series<String, Number> processedSeries = analyticsService.revenueSeriesFor(period);
        revenueChart.getData().clear();
        revenueChart.getData().add(processedSeries);
    }

    private void updateTopSellersChart(AnalyticsService analyticsService, AnalyticsService.TimePeriod period)
            throws SQLException {
        var topSellers = analyticsService.topSellersFor(period);
        topSellersChart.getChildren().clear();
        if (topSellers.isEmpty()) {
            topSellersEmpty.setVisible(true);
            topSellersEmpty.setManaged(true);
            return;
        }
        topSellersEmpty.setVisible(false);
        topSellersEmpty.setManaged(false);

        int maxUnitsSold = topSellers.stream()
                .mapToInt(TopSellerDTO::getUnitsSold)
                .max()
                .orElse(1);
        List<Node> rows = new ArrayList<>();
        for (TopSellerDTO seller : topSellers) {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource(
                        "/org/example/sriptor/views/topSellerRow.fxml"));
                Node row = loader.load();
                loader.<topSellerRowController>getController().setData(seller, maxUnitsSold);
                rows.add(row);
            } catch (IOException e) {
                logger.error("Failed to load a top-seller row", e);
                throw new IllegalStateException("Top sellers could not be displayed", e);
            }
        }
        topSellersChart.getChildren().setAll(rows);
    }


}
