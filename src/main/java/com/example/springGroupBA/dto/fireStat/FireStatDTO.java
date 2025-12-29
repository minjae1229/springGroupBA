package com.example.springGroupBA.dto.fireStat;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public class FireStatDTO {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Response(
            @JsonProperty("currentCount") Integer currentCount,
            @JsonProperty("data") List<Item> data,
            @JsonProperty("matchCount") Integer matchCount,
            @JsonProperty("totalCount") Integer totalCount
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(
            // 1. 날짜 관련 키값 총집합
            @JsonAlias({
                    "화재발생년월일", "일시", "화재발생일시",   // 한글 케이스
                    "occrDt", "occr_dt", "date", "ymd"     // 영어 케이스 (occrDt가 유력)
            })
            String date,

            // 2. 지역 관련 키값 총집합
            @JsonAlias({
                    "시도", "시도명", "지역",
                    "sido", "sidoNm", "sido_nm", "region"  // sidoNm이 유력
            })
            String location,

            // 3. 인명피해 소계
            @JsonAlias({
                    "인명피해(명)소계", "인명피해소계",
                    "stotDmgPeopCnt", "dmgPeopCnt", "casualtyTotal" // stotDmgPeopCnt 유력
            })
            String casualtyCount,

            // 4. 사망
            @JsonAlias({
                    "사망", "사망자수",
                    "deathPeopCnt", "deathCnt", "death" // deathPeopCnt 유력
            })
            String deathCount,

            // 5. 부상
            @JsonAlias({
                    "부상", "부상자수",
                    "injPeopCnt", "injuryCnt", "injury" // injPeopCnt 유력
            })
            String injuryCount,

            // 6. 재산피해
            @JsonAlias({
                    "재산피해소계",
                    "propDmg", "propertyDamage", "stotPropDmg"
            })
            String propertyDamage
    ) {
        // 로그 찍을 때 내용을 보기 위해 toString 오버라이드 (Record는 기본 제공하지만 확실하게)
        @Override
        public String toString() {
            return "Item{" +
                    "date='" + date + '\'' +
                    ", location='" + location + '\'' +
                    ", casualty='" + casualtyCount + '\'' +
                    ", death='" + deathCount + '\'' +
                    ", injury='" + injuryCount + '\'' +
                    '}';
        }
    }
}