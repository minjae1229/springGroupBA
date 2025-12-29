package com.example.springGroupBA.service;

import com.example.springGroupBA.entity.fireStat.FireStat;
import com.example.springGroupBA.dto.fireStat.FireStatDTO;
import com.example.springGroupBA.repository.fireStat.FireStatRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Service
@RequiredArgsConstructor
public class FireStatService {

    private final FireStatRepository fireStatRepository;
    private final ObjectMapper objectMapper;
    private final PlatformTransactionManager transactionManager;

    private static final AtomicBoolean isSyncing = new AtomicBoolean(false);

    @Value("${api.public-data.base-url}")
    private String baseUrl;

    @Value("${api.public-data.key}")
    private String apiKey;

    private final Map<Integer, String> apiEndpoints = Map.of(
            2024, "/15060386/v1/uddi:fa73f7a3-dfa1-4b0a-ada8-dcd8333ba9e4",
            2023, "/15060386/v1/uddi:9951ec3f-d1c9-49e8-9ed4-f026c39a7925",
            2022, "/15060386/v1/uddi:cb73d6d5-064c-4dd2-a136-8c3069aa1fe2",
            2021, "/15060386/v1/uddi:dd407ff5-f23a-4d46-b90b-dc37505fb02c",
            2020, "/15060386/v1/uddi:bd8a7575-d4c9-4a22-a972-fac12348dd7e"
    );

    @Transactional(readOnly = true)
    public List<FireStat> getStatsByYear(Integer year) {
        return fireStatRepository.findAllByYearOrderByLocationAsc(year);
    }

    /**
     * [개선] 데이터 존재 여부를 먼저 확인하여 불필요한 동기화 방지
     */
    public void syncApiDataForYear(Integer targetYear) {
        // 1. 이미 해당 연도의 데이터가 DB에 있으면 API를 호출하지 않고 종료
        if (fireStatRepository.existsByYear(targetYear)) {
            log.info("{}년도 데이터가 이미 존재합니다. 동기화를 건너뜁니다.", targetYear);
            return;
        }

        // 2. 중복 실행 방지
        if (!isSyncing.compareAndSet(false, true)) {
            log.warn("{}년도 동기화가 이미 진행 중입니다.", targetYear);
            return;
        }

        try {
            String endPoint = apiEndpoints.get(targetYear);
            if (endPoint == null) return;

            JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory();
            requestFactory.setReadTimeout(Duration.ofSeconds(10));

            RestClient restClient = RestClient.builder().requestFactory(requestFactory).build();
            Map<String, FireStat> statMap = new ConcurrentHashMap<>();
            AtomicInteger totalCount = new AtomicInteger(0);

            log.info("=== {}년도 동기화 프로세스 가동 ===", targetYear);

            for (int page = 1; page <= 50; page++) {
                try {
                    FireStatDTO.Response response = fetchPageData(restClient, endPoint, page, 1000);
                    if (response == null || response.data() == null || response.data().isEmpty()) break;

                    for (FireStatDTO.Item item : response.data()) {
                        aggregateItem(statMap, item, targetYear);
                    }
                    totalCount.addAndGet(response.data().size());
                    Thread.sleep(50);
                } catch (Exception e) {
                    log.error("페이지 {}에서 오류: {}", page, e.getMessage());
                    break;
                }
            }

            if (!statMap.isEmpty()) {
                saveWithTransaction(statMap, targetYear);
                log.info("{}년도 동기화 완료 ({}건)", targetYear, totalCount.get());
            }
        } finally {
            isSyncing.set(false);
        }
    }

    private void saveWithTransaction(Map<String, FireStat> statMap, Integer year) {
        TransactionStatus status = transactionManager.getTransaction(new DefaultTransactionDefinition());
        try {
            // 삭제 후 삽입 (Upsert 로직)
            if (fireStatRepository.existsByYear(year)) {
                fireStatRepository.deleteByYear(year);
                fireStatRepository.flush();
            }
            fireStatRepository.saveAll(statMap.values());
            transactionManager.commit(status);
        } catch (Exception e) {
            transactionManager.rollback(status);
            log.error("DB 저장 중 오류 발생 및 롤백", e);
        }
    }

    private void aggregateItem(Map<String, FireStat> statMap, FireStatDTO.Item item, Integer targetYear) {
        String dateStr = item.date();
        if (dateStr == null || dateStr.length() < 4) return;
        try {
            if (Integer.parseInt(dateStr.substring(0, 4)) != targetYear) return;
        } catch (Exception e) { return; }

        String loc = item.location();
        if (loc == null || loc.isBlank()) return;

        int casualty = parseToInt(item.casualtyCount());
        if (casualty == 0) casualty = parseToInt(item.deathCount()) + parseToInt(item.injuryCount());

        final int finalC = casualty;
        statMap.compute(loc, (k, v) -> {
            if (v == null) return FireStat.builder().year(targetYear).location(loc).fireCount(1).casualtyCount(finalC).build();
            return FireStat.builder().id(v.getId()).year(targetYear).location(loc).fireCount(v.getFireCount() + 1).casualtyCount(v.getCasualtyCount() + finalC).build();
        });
    }

    private FireStatDTO.Response fetchPageData(RestClient client, String endPoint, int page, int perPage) throws Exception {
        String url = String.format("%s%s?page=%d&perPage=%d&serviceKey=%s", baseUrl, endPoint, page, perPage, apiKey);
        String raw = client.get().uri(URI.create(url)).retrieve().body(String.class);
        return objectMapper.readValue(raw, FireStatDTO.Response.class);
    }

    private int parseToInt(String val) {
        if (val == null || val.isBlank()) return 0;
        try { return Integer.parseInt(val.replaceAll("[^0-9]", "")); } catch (Exception e) { return 0; }
    }
}