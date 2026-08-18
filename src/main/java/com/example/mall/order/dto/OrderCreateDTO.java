package com.example.mall.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class OrderCreateDTO {

    @NotEmpty(message = "订单项不能为空")
    @Valid
    private List<OrderItemDTO> items;

    @NotBlank(message = "收货人不能为空")
    @Size(max = 64)
    private String receiverName;

    @NotBlank(message = "收货电话不能为空")
    @Size(max = 20)
    private String receiverPhone;

    @NotBlank(message = "收货地址不能为空")
    @Size(max = 255)
    private String receiverAddress;

    /**
     * 幂等 key：前端进结算页时生成 UUID，提交订单带上 ——
     * 双击/网络重试/用户狂点按钮都是同一个 key，服务端只认第一次
     */
    @NotBlank(message = "idempotentKey 不能为空")
    @Size(max = 64)
    private String idempotentKey;

    @Data
    public static class OrderItemDTO {
        @NotNull(message = "skuId 不能为空")
        private Long skuId;

        @NotNull(message = "quantity 不能为空")
        private Integer quantity;
    }
}
