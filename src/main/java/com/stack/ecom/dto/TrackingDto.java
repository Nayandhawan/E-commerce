package com.stack.ecom.dto;

import com.stack.ecom.enums.OrderStatus;

import java.util.Date;
import java.util.UUID;

/** Public, so it holds no name, street or amount. */
public record TrackingDto(UUID trackingId, OrderStatus orderStatus, Date date, String city, String state) {
}
