package com.example.springGroupBA.repository.dbShop;

import com.example.springGroupBA.constant.OrderStatus;
import com.example.springGroupBA.entity.dbShop.Order;
import com.example.springGroupBA.entity.dbShop.QOrder;
import com.example.springGroupBA.entity.member.QMember;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.JPQLQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;
import org.springframework.data.jpa.repository.support.QuerydslRepositorySupport;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class OrderSearchImpl extends QuerydslRepositorySupport implements OrderSearch {

    public OrderSearchImpl() {
        super(Order.class);
    }

    @Override
    public Page<Order> searchOrder(Long memberId, String type, String keyword, String startDate, String endDate, OrderStatus status, Pageable pageable) {

        QOrder order = new QOrder("orderInfo");
        QMember member = QMember.member;

        JPQLQuery<Order> query = from(order);
        query.leftJoin(order.member, member);

        BooleanBuilder booleanBuilder = new BooleanBuilder();

        // 1. 회원 필터링 (일반 유저용)
        if (memberId != null) {
            booleanBuilder.and(member.id.eq(memberId));
        }

        // 2. 상태 검색
        if (status != null) {
            booleanBuilder.and(order.status.eq(status));
        }

        // 3. 키워드 검색 [개선사항 3번 적용]
        // 기존 booleanBuilder에 직접 .or()를 하면 (상태조건) OR (키워드)가 되어 필터링이 깨집니다.
        // 키워드 조건만 따로 묶어서 AND (키워드 조건들 중 하나) 형태로 만들어야 합니다.
        if (type != null && keyword != null && !keyword.trim().isEmpty()) {
            BooleanBuilder searchBuilder = new BooleanBuilder(); // 별도의 빌더 생성

            switch (type) {
                case "n": // 주문자 이름
                    searchBuilder.or(member.name.contains(keyword));
                    break;
                case "r": // 수령인 이름
                    searchBuilder.or(order.receiverName.contains(keyword));
                    break;
                case "p": // 상품명 검색
                    searchBuilder.or(order.orderItems.any().product.name.contains(keyword));
                    break;
                case "nr": // 주문자 + 수령인
                    searchBuilder.or(member.name.contains(keyword));
                    searchBuilder.or(order.receiverName.contains(keyword));
                    break;
            }
            // 전체 조건에 AND로 결합: (기존조건) AND (검색어조건)
            booleanBuilder.and(searchBuilder);
        }

        // 4. 날짜 검색
        if (startDate != null && !startDate.isEmpty()) {
            LocalDateTime start = LocalDate.parse(startDate, DateTimeFormatter.ISO_DATE).atStartOfDay();
            booleanBuilder.and(order.orderDate.goe(start));
        }
        if (endDate != null && !endDate.isEmpty()) {
            LocalDateTime end = LocalDate.parse(endDate, DateTimeFormatter.ISO_DATE).atTime(LocalTime.MAX);
            booleanBuilder.and(order.orderDate.loe(end));
        }

        query.where(booleanBuilder);

        // 정렬 및 페이징 적용
        PathBuilder<Order> entityPath = new PathBuilder<>(Order.class, "orderInfo");
        Querydsl querydsl = new Querydsl(getEntityManager(), entityPath);
        querydsl.applyPagination(pageable, query);

        List<Order> list = query.fetch();
        long count = query.fetchCount();

        return new PageImpl<>(list, pageable, count);
    }
}