package com.example.springGroupBA.controller;

import com.example.springGroupBA.entity.fireStat.FireStat;
import com.example.springGroupBA.service.FireStatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Slf4j
@Controller
@RequiredArgsConstructor
@RequestMapping("/fireStat")
public class FireStatController {

    private final FireStatService fireStatService;

    @GetMapping("/fireStatList")
    public String index() {
        return "fireStat/fireStatList";
    }

    @PostMapping("/search")
    public String search(@RequestParam("year") Integer year, Model model) {

        // 1. 데이터 동기화 시도 (메서드 내부에서 중복 실행 차단됨)
        // 주의: 이 과정이 몇 초 걸릴 수 있으므로, 사용자는 잠시 기다리게 됩니다.
        fireStatService.syncApiDataForYear(year);

        // 2. 조회 (가장 최신화된 DB 데이터를 가져옴)
        List<FireStat> stats = fireStatService.getStatsByYear(year);

        if (stats == null || stats.isEmpty()) {
            model.addAttribute("message", "데이터를 가져오는 중이거나 결과가 없습니다. 잠시 후 다시 시도해 주세요.");
            model.addAttribute("selectedYear", year);
            return "fireStat/fireStatList";
        }

        // 통계 계산
        int totalFireCount = stats.stream().mapToInt(s -> s.getFireCount() != null ? s.getFireCount() : 0).sum();
        int totalCasualtyCount = stats.stream().mapToInt(s -> s.getCasualtyCount() != null ? s.getCasualtyCount() : 0).sum();

        model.addAttribute("selectedYear", year);
        model.addAttribute("stats", stats);
        model.addAttribute("totalFireCount", totalFireCount);
        model.addAttribute("totalCasualtyCount", totalCasualtyCount);

        return "fireStat/fireStatList";
    }
}