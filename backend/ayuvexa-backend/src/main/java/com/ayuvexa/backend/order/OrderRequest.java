package com.ayuvexa.backend.order;

import java.math.BigDecimal;
import java.util.List;

/** What the member wants to buy. Prices are never taken from here. @param items null to order the saved cart;
 * @param shoppingAmount paid from the shopping wallet, whatever the payment method for the rest is */
public record OrderRequest(List<Line> items, String paymentMethod, BigDecimal walletAmount, BigDecimal shoppingAmount,
		String address,
		Shipping shipping, String orderType, String customerName, String customerMobile) {

	public record Line(String productId, Integer qty) {
	}

	public record Shipping(String name, String mobile, String line1, String city, String state, String pincode) {
	}

}
