package com.example.springGroupBA.service;

import com.example.springGroupBA.constant.OrderStatus;
import com.example.springGroupBA.dto.PageRequestDTO;
import com.example.springGroupBA.dto.PageResultDTO;
import com.example.springGroupBA.dto.dbShop.CartDetailDTO;
import com.example.springGroupBA.dto.dbShop.PaymentDTO;
import com.example.springGroupBA.entity.dbShop.CartItem;
import com.example.springGroupBA.entity.dbShop.DbProduct;
import com.example.springGroupBA.entity.dbShop.Order;
import com.example.springGroupBA.entity.dbShop.OrderItem;
import com.example.springGroupBA.entity.member.Member;
import com.example.springGroupBA.repository.dbShop.CartItemRepository;
import com.example.springGroupBA.repository.dbShop.DbProductRepository;
import com.example.springGroupBA.repository.dbShop.OrderRepository;
import com.example.springGroupBA.repository.member.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class OrderService {

    private final MemberRepository memberRepository;
    private final CartItemRepository cartItemRepository;
    private final OrderRepository orderRepository;
    private final DbProductRepository productRepository;

    // [기존 유지] 장바구니 선택 주문용 조회
    @Transactional(readOnly = true)
    public List<CartDetailDTO> getSelectedCartItems(List<Long> cartItemIds) {
        List<CartItem> cartItems = cartItemRepository.findAllById(cartItemIds);
        return cartItems.stream().map(ci -> CartDetailDTO.builder()
                .cartItemId(ci.getId())
                .productId(ci.getProduct().getId())
                .name(ci.getProduct().getName())
                .price(ci.getProduct().getPrice())
                .count(ci.getCount())
                .mainImage(ci.getProduct().getMainImage())
                .category(ci.getProduct().getCategory().name()) // Enum 전달 (DTO 수정 확인 필요)
                .build()).collect(Collectors.toList());
    }

    // [기존 유지] 주문 처리 (장바구니/바로구매 통합)
    public void processOrder(String email, PaymentDTO paymentDTO) {
        Member member = memberRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보가 없습니다."));

        List<CartItem> orderTargets = new ArrayList<>();

        // 1. 바로 구매 (productId 존재)
        if (paymentDTO.getProductId() != null && paymentDTO.getProductId() > 0) {
            DbProduct product = productRepository.findById(paymentDTO.getProductId())
                    .orElseThrow(() -> new IllegalArgumentException("상품 정보가 없습니다."));

            CartItem directItem = CartItem.builder()
                    .product(product)
                    .count(paymentDTO.getCount())
                    .build();
            orderTargets.add(directItem);
        }
        // 2. 장바구니 구매
        else {
            if (paymentDTO.getCartItemIds() == null || paymentDTO.getCartItemIds().isEmpty()) {
                throw new IllegalArgumentException("주문할 상품이 없습니다.");
            }
            orderTargets = cartItemRepository.findAllById(paymentDTO.getCartItemIds());
        }

        if (orderTargets.isEmpty()) throw new IllegalArgumentException("주문 대상이 유효하지 않습니다.");

        int expectedTotalPrice = 0;
        for (CartItem ci : orderTargets) {
            expectedTotalPrice += ci.getProduct().getPrice() * ci.getCount();
        }

        Order order = Order.builder()
                .member(member)
                .orderDate(LocalDateTime.now())
                .status(OrderStatus.PAYMENT_COMPLETED)
                .totalPrice(expectedTotalPrice)
                .receiverName(paymentDTO.getReceiverName())
                .receiverPhone(paymentDTO.getReceiverPhone())
                .address(paymentDTO.getAddress())
                .deliveryRequest(paymentDTO.getDeliveryRequest())
                .impUid(paymentDTO.getImpUid())
                .merchantUid(paymentDTO.getMerchantUid())
                .build();

        for (CartItem ci : orderTargets) {
            DbProduct product = ci.getProduct();
            if (product.getStock() < ci.getCount()) {
                throw new IllegalArgumentException("재고 부족: " + product.getName());
            }
            product.setStock(product.getStock() - ci.getCount());

            OrderItem orderItem = OrderItem.builder()
                    .order(order)
                    .product(product)
                    .count(ci.getCount())
                    .orderPrice(ci.getProduct().getPrice())
                    .build();

            order.getOrderItems().add(orderItem);
        }

        orderRepository.save(order);

        // 장바구니 구매 시 장바구니 삭제
        if (paymentDTO.getCartItemIds() != null && !paymentDTO.getCartItemIds().isEmpty()) {
            List<CartItem> itemsToDelete = orderTargets.stream()
                    .filter(item -> item.getId() != null)
                    .collect(Collectors.toList());
            if(!itemsToDelete.isEmpty()) {
                cartItemRepository.deleteAll(itemsToDelete);
            }
        }
    }

    // [내 주문 목록 조회]
    @Transactional(readOnly = true)
    public List<Order> getMyOrderList(String email) {
        Member member = memberRepository.findByEmail(email).orElseThrow();
        return orderRepository.findByMemberId(member.getId());
    }

    // 구매 확정
    public void confirmOrder(Long orderId, String email) {
        // 1. 주문 조회
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("주문 정보를 찾을 수 없습니다."));

        // 2. 현재 로그인한 회원 조회 (DB에서 확실하게 가져옴)
        Member currentMember = memberRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));

        // [수정 핵심] 객체.getEmail() 대신 ID(PK)끼리 비교
        // order.getMember()가 프록시 상태여도 getId()는 DB 조회 없이 확인 가능
        if (!order.getMember().getId().equals(currentMember.getId())) {
            throw new IllegalArgumentException("본인의 주문만 구매확정 할 수 있습니다.");
        }

        if (order.getStatus() == OrderStatus.DELIVERED) {
            order.setStatus(OrderStatus.CONFIRMED);
            orderRepository.saveAndFlush(order); // 즉시 반영
        } else {
            throw new IllegalStateException("배송완료 상태에서만 가능합니다.");
        }
    }

    // 취소 요청
    public void requestCancel(Long orderId, String email) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("주문 정보를 찾을 수 없습니다."));

        Member currentMember = memberRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));

        // [수정 핵심] ID 비교로 변경
        if (!order.getMember().getId().equals(currentMember.getId())) {
            throw new IllegalArgumentException("본인의 주문만 취소할 수 있습니다.");
        }

        List<OrderStatus> cancellable = Arrays.asList(
                OrderStatus.PAYMENT_COMPLETED, OrderStatus.PREPARING,
                OrderStatus.SHIPPING, OrderStatus.DELIVERED
        );

        if (cancellable.contains(order.getStatus())) {
            order.setStatus(OrderStatus.CANCEL_REQUESTED);
            orderRepository.saveAndFlush(order);
        } else {
            throw new IllegalStateException("취소 요청 불가 상태");
        }
    }

    // 반품 요청
    public void requestReturn(Long orderId, String email) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("주문 정보를 찾을 수 없습니다."));

        Member currentMember = memberRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));

        // [수정 핵심] ID 비교로 변경
        if (!order.getMember().getId().equals(currentMember.getId())) {
            throw new IllegalArgumentException("본인의 주문만 반품할 수 있습니다.");
        }

        if (order.getStatus() == OrderStatus.CONFIRMED) {
            order.setStatus(OrderStatus.RETURN_REQUESTED);
            orderRepository.saveAndFlush(order);
        } else {
            throw new IllegalStateException("구매확정 상태에서만 가능");
        }
    }

    // 관리자: 일괄 업데이트 (List)
    @Transactional
    public void updateOrdersStatus(List<Long> orderIds, OrderStatus status) {
        if (orderIds == null || orderIds.isEmpty()) return;
        List<Order> orders = orderRepository.findAllById(orderIds);
        for (Order order : orders) {
            order.setStatus(status);
        }
    }

    // 관리자: 단일 업데이트
    public void updateOrderStatus(Long orderId, OrderStatus status) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(status);
    }

    // 관리자 리스트 조회
    @Transactional(readOnly = true)
    public PageResultDTO<Order, Order> getAdminOrderList(PageRequestDTO requestDTO, String startDate, String endDate, OrderStatus status) {
        Pageable pageable = requestDTO.getPageable(Sort.by("orderDate").descending());
        Page<Order> result = orderRepository.searchOrder(
                null,
                requestDTO.getType(),
                requestDTO.getKeyword(),
                startDate,
                endDate,
                status,
                pageable
        );
        Function<Order, Order> fn = (entity -> entity);
        return new PageResultDTO<>(result, fn);
    }

    @Transactional(readOnly = true)
    public PageResultDTO<Order, Order> getUserOrderList(String email, PageRequestDTO requestDTO, String startDate, String endDate, OrderStatus status) {
        Member member = memberRepository.findByEmail(email).orElseThrow();
        Long memberId = member.getId();

        Pageable pageable = requestDTO.getPageable(Sort.by("orderDate").descending());

        Page<Order> result = orderRepository.searchOrder(
                memberId,
                "p",
                requestDTO.getKeyword(),
                startDate,
                endDate,
                status,
                pageable
        );

        // [수정] 지연 로딩 문제 해결: 엔티티를 View에서 쓸 때 트랜잭션이 없으므로 미리 로딩해준다.
        result.getContent().forEach(order -> {
            Hibernate.initialize(order.getOrderItems()); // 주문 상품 목록 강제 로딩
            order.getOrderItems().forEach(item -> {
                Hibernate.initialize(item.getProduct()); // 각 주문 상품의 상세 정보 강제 로딩
            });
        });

        Function<Order, Order> fn = (entity -> entity);
        return new PageResultDTO<>(result, fn);
    }

}