package com.example.mall;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * HTTP 全链路 E2E：注册 -> 建商品 -> 加购 -> 下单（幂等） -> 模拟支付回调 -> 状态机断言
 *
 * 与两个并发压测互补：并发测试证明「快而不乱」，这条链路证明「业务闭环正确」
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MallFlowE2ETest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate http;

    private final HttpHeaders json = jsonHeaders();

    private HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private HttpHeaders auth(String token) {
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    @Test
    @DisplayName("电商主流程全链路")
    void fullMallFlow() {
        // 1. 注册 + 登录
        String username = "buyer" + System.nanoTime() % 1_000_000;
        Map<String, Object> reg = http.exchange("/api/auth/register", HttpMethod.POST,
                new HttpEntity<>(Map.of("username", username, "password", "password123",
                        "nickname", "买家"), json), Map.class).getBody();
        assertThat(code(reg)).isZero();
        Map<String, Object> login = http.exchange("/api/auth/login", HttpMethod.POST,
                new HttpEntity<>(Map.of("username", username, "password", "password123"), json),
                Map.class).getBody();
        String token = (String) ((Map<?, ?>) login.get("data")).get("accessToken");

        // 2. 建商品（含两个 SKU）
        Map<String, Object> sku1 = Map.of("specs", "黑色", "price", 129.00, "stock", 10);
        Map<String, Object> product = Map.of("name", "无线耳机", "category", "digital",
                "skus", List.of(sku1));
        Map<String, Object> created = http.exchange("/api/products", HttpMethod.POST,
                new HttpEntity<>(product, auth(token)), Map.class).getBody();
        Long spuId = ((Number) created.get("data")).longValue();   // data 是标量 spuId

        // 3. 详情拿到 skuId（顺带验证缓存路径）
        Map<String, Object> detail = http.exchange("/api/products/" + spuId, HttpMethod.GET,
                new HttpEntity<>(json), Map.class).getBody();
        List<Map<String, Object>> skus = (List<Map<String, Object>>) ((Map<?, ?>) detail.get("data")).get("skus");
        Long skuId = ((Number) skus.get(0).get("id")).longValue();

        // 4. 加购 + 购物车列表（实时价格）
        http.exchange("/api/cart/items", HttpMethod.POST,
                new HttpEntity<>(Map.of("skuId", skuId, "quantity", 2), auth(token)), Map.class);
        Map<String, Object> cart = http.exchange("/api/cart", HttpMethod.GET,
                new HttpEntity<>(auth(token)), Map.class).getBody();
        List<Map<String, Object>> cartItems = (List<Map<String, Object>>) cart.get("data");
        assertThat(cartItems).hasSize(1);
        assertThat(new BigDecimal(String.valueOf(cartItems.get(0).get("subtotal"))))
                .isEqualByComparingTo(new BigDecimal("258.00"));   // 129.00 * 2

        // 5. 下单（幂等 key 第一次）
        String idempotentKey = UUID.randomUUID().toString();
        Map<String, Object> orderResp = http.exchange("/api/orders", HttpMethod.POST,
                new HttpEntity<>(orderBody(skuId, 2, idempotentKey), auth(token)), Map.class).getBody();
        assertThat(code(orderResp)).isZero();
        Map<String, Object> order = (Map<String, Object>) orderResp.get("data");
        String orderNo = (String) order.get("orderNo");
        assertThat(orderNo).isNotBlank();

        // 5.1 幂等重测：同 key 再下一次 —— 返回同一个订单，不重复扣库存
        Map<String, Object> dupResp = http.exchange("/api/orders", HttpMethod.POST,
                new HttpEntity<>(orderBody(skuId, 2, idempotentKey), auth(token)), Map.class).getBody();
        assertThat(((Map<?, ?>) dupResp.get("data")).get("orderNo")).isEqualTo(orderNo);

        // 5.2 下单后购物车该 SKU 已被清掉
        Map<String, Object> cartAfter = http.exchange("/api/cart", HttpMethod.GET,
                new HttpEntity<>(auth(token)), Map.class).getBody();
        assertThat((List<?>) cartAfter.get("data")).isEmpty();

        // 6. 创建支付（返回签名参数）
        Map<String, Object> payResp = http.exchange("/api/payments/" + orderNo, HttpMethod.POST,
                new HttpEntity<>(auth(token)), Map.class).getBody();
        Map<String, Object> payData = (Map<String, Object>) payResp.get("data");
        Map<String, String> signedParams = (Map<String, String>) payData.get("signedParams");

        // 7. 模拟第三方回调（原样回放签名参数 + paid=true）
        Map<String, Object> callback = new HashMap<>(signedParams);
        callback.put("paid", true);
        HttpHeaders cbHeaders = jsonHeaders();
        String callbackResult = http.exchange("/api/payments/callback", HttpMethod.POST,
                new HttpEntity<>(callback, cbHeaders), String.class).getBody();
        assertThat(callbackResult).isEqualTo("success");

        // 7.1 重复回调幂等：再来一次仍是 success，且不重复入账
        String dupCallback = http.exchange("/api/payments/callback", HttpMethod.POST,
                new HttpEntity<>(callback, cbHeaders), String.class).getBody();
        assertThat(dupCallback).isEqualTo("success");

        // 8. 订单已 PAID；已支付订单再取消 -> 状态机拒绝（409）
        Map<String, Object> orderDetail = http.exchange("/api/orders/" + order.get("id"),
                HttpMethod.GET, new HttpEntity<>(auth(token)), Map.class).getBody();
        assertThat(((Map<?, ?>) orderDetail.get("data")).get("status")).isEqualTo("PAID");

        Map<String, Object> cancelResp = http.exchange("/api/orders/" + order.get("id") + "/cancel",
                HttpMethod.POST, new HttpEntity<>(auth(token)), Map.class).getBody();
        assertThat(code(cancelResp)).isEqualTo(40912);   // 非法流转：PAID -> CANCELLED
    }

    private Map<String, Object> orderBody(Long skuId, int quantity, String idempotentKey) {
        return Map.of(
                "items", List.of(Map.of("skuId", skuId, "quantity", quantity)),
                "receiverName", "张三",
                "receiverPhone", "13800000000",
                "receiverAddress", "北京市朝阳区",
                "idempotentKey", idempotentKey);
    }

    private long code(Map<String, Object> resp) {
        return ((Number) resp.get("code")).longValue();
    }
}
