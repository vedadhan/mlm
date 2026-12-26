package com.ayuvexa.backend.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * @param status the name the website uses: a CONFIRMED order is "processing"
 * @param orderStatus the status in the database
 */
public record OrderView(String id, String memberId, String memberName, Instant date, List<Item> items,
		BigDecimal totalDp, long totalBv, String paymentMode, String status, String address, BigDecimal totalPv,
		BigDecimal payable, BigDecimal walletAmount, BigDecimal shoppingAmount, BigDecimal gatewayAmount, String type, String invoiceNo,
		String courier, String trackingNo, String cancelReason, String paymentMethod, String orderStatus,
		@JsonInclude(JsonInclude.Include.NON_NULL) String customerName,
		@JsonInclude(JsonInclude.Include.NON_NULL) String customerMobile) {

	public record Item(String productId, String name, int qty, BigDecimal dp, BigDecimal mrp, long bv) {
	}

}
