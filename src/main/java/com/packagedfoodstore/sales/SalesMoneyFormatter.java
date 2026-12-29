package com.packagedfoodstore.sales;

import java.text.NumberFormat;
import java.util.Locale;

import javax.money.MonetaryAmount;

import org.springframework.stereotype.Component;

@Component("salesMoneyFormatter")
public class SalesMoneyFormatter {

    public String format(MonetaryAmount amount) {

        if (amount == null) {
            return "";
        }

        if (!"VND".equals(amount.getCurrency().getCurrencyCode())) {
            return amount.toString();
        }

        NumberFormat formatter = NumberFormat.getNumberInstance(
            Locale.forLanguageTag("vi-VN")
        );

        formatter.setMinimumFractionDigits(0);
        formatter.setMaximumFractionDigits(2);

        return formatter.format(
            amount.getNumber().numberValue(java.math.BigDecimal.class)
        ) + " đ";
    }
}