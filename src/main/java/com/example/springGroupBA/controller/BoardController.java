package com.example.springGroupBA.controller;

import com.example.springGroupBA.constant.ReportReason;
import com.example.springGroupBA.dto.PageRequestDTO;
import com.example.springGroupBA.dto.board.BoardDTO;
import com.example.springGroupBA.dto.board.BoardReplyDTO;
import com.example.springGroupBA.service.BoardService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;

@Slf4j
@Controller
@RequiredArgsConstructor
@RequestMapping("/board")
public class BoardController {

    private final BoardService boardService;

    // 1. 목록 조회 (PDS와 동일한 PageResultDTO 사용)
    @GetMapping("/boardList")
    public String boardListGet(PageRequestDTO pageRequestDTO, Model model) {
        model.addAttribute("result", boardService.getBoardList(pageRequestDTO));
        return "board/boardList";
    }

    // 2. 글쓰기 폼
    @GetMapping("/boardInput")
    public String boardInputGet() {
        return "board/boardInput";
    }

    // 3. 글쓰기 처리
    @PostMapping("/boardInput")
    public String boardInputPost(BoardDTO dto,
                                 @RequestParam("uploadFiles") List<MultipartFile> files,
                                 @AuthenticationPrincipal UserDetails user,
                                 RedirectAttributes redirectAttributes) {
        if (user == null) return "redirect:/member/memberLogin";

        boardService.setBoardInput(dto, files, user.getUsername()); // 이메일 전달
        redirectAttributes.addFlashAttribute("message", "게시글이 등록되었습니다.");
        return "redirect:/board/boardList";
    }

    @PostMapping("/imageUpload")
    @ResponseBody
    public Map<String, Object> imageUpload(@RequestParam("upload") MultipartFile upload) {
        return boardService.uploadImage(upload);
    }

    // 4. 상세 보기 (PDS 스타일 통일)
    @GetMapping("/boardContent")
    public String boardContentGet(@RequestParam("id") Long id,
                                  @ModelAttribute("pageRequestDTO") PageRequestDTO pageRequestDTO,
                                  @AuthenticationPrincipal UserDetails user,
                                  HttpServletRequest request,
                                  Model model,
                                  RedirectAttributes redirectAttributes) {

        String email = (user != null) ? user.getUsername() : "guest";
        boolean isAdmin = request.isUserInRole("ROLE_ADMIN");

        // Service에서 조회수 로직(세션) 처리
        BoardDTO dto = boardService.getBoard(id, request.getSession(), email);

        // [체크 1] 블라인드
        if (dto.getIsBlind() && !isAdmin) {
            redirectAttributes.addFlashAttribute("message", "블라인드된 게시글입니다.");
            return "redirect:/board/boardList?page=" + pageRequestDTO.getPage();
        }

        // [체크 2] 비밀글 (작성자 이메일 vs 로그인 이메일 비교)
        if ("NO".equals(dto.getOpenSw())) {
            if (!email.equals(dto.getEmail()) && !isAdmin) {
                redirectAttributes.addFlashAttribute("message", "비공개 게시글입니다.");
                return "redirect:/board/boardList?page=" + pageRequestDTO.getPage();
            }
        }

        model.addAttribute("dto", dto);
        model.addAttribute("replyList", boardService.getReplyList(id));

        return "board/boardContent";
    }

    // 5. 수정 폼
    @GetMapping("/boardUpdate")
    public String boardUpdateGet(@RequestParam Long id,
                                 @ModelAttribute("pageRequestDTO") PageRequestDTO pageRequestDTO,
                                 @AuthenticationPrincipal UserDetails user,
                                 HttpServletRequest request,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        if (user == null) return "redirect:/member/memberLogin";

        BoardDTO dto = boardService.getBoard(id, request.getSession(), user.getUsername());

        if (!dto.getEmail().equals(user.getUsername()) && !request.isUserInRole("ROLE_ADMIN")) {
            redirectAttributes.addFlashAttribute("message", "수정 권한이 없습니다.");
            return "redirect:/board/boardContent?id=" + id;
        }

        model.addAttribute("dto", dto);
        return "board/boardUpdate";
    }

    // 6. 수정 처리
    @PostMapping("/boardUpdate")
    public String boardUpdatePost(BoardDTO dto,
                                  @RequestParam(value = "uploadFiles", required = false) List<MultipartFile> uploadFiles,
                                  @RequestParam(value = "deleteFiles", required = false) List<Long> deleteFiles,
                                  @ModelAttribute("pageRequestDTO") PageRequestDTO pageRequestDTO,
                                  RedirectAttributes redirectAttributes) {

        boardService.modify(dto, uploadFiles, deleteFiles);

        redirectAttributes.addFlashAttribute("message", "수정되었습니다.");
        redirectAttributes.addAttribute("id", dto.getId());
        redirectAttributes.addAttribute("page", pageRequestDTO.getPage());
        redirectAttributes.addAttribute("type", pageRequestDTO.getType());
        redirectAttributes.addAttribute("keyword", pageRequestDTO.getKeyword());

        return "redirect:/board/boardContent";
    }

    // 7. 삭제
    @PostMapping("/delete")
    public String delete(@RequestParam Long id, RedirectAttributes redirectAttributes) {
        boardService.deleteBoard(id);
        redirectAttributes.addFlashAttribute("message", "삭제되었습니다.");
        return "redirect:/board/boardList";
    }

    // 8. 추천/비추천 (세션 기반)
    @GetMapping("/vote/{id}")
    public String vote(@PathVariable Long id, @RequestParam String type,
                       HttpServletRequest request,
                       RedirectAttributes redirectAttributes) {

        boolean success = boardService.setGoodBad(id, type, request.getSession());
        if (success) redirectAttributes.addFlashAttribute("message", "반영되었습니다.");
        else redirectAttributes.addFlashAttribute("message", "이미 참여하셨습니다.");

        return "redirect:/board/boardContent?id=" + id;
    }

    // 9. 신고
    @PostMapping("/report")
    public String reportBoard(
            @RequestParam Long boardId,
            @RequestParam ReportReason reason, // Enum으로 자동 매핑됨
            @RequestParam(required = false) String customReason,
            @AuthenticationPrincipal UserDetails userDetails, // 현재 로그인 유저 정보
            RedirectAttributes redirectAttributes) {

        // 로그인한 사용자 아이디 (시연용으로 없을 경우 예외처리 주의)
        String mid = userDetails.getUsername();

        // 서비스 호출
        boardService.reportBoard(boardId, mid, reason, customReason);

        redirectAttributes.addFlashAttribute("message", "신고가 정상적으로 접수되었습니다.");
        return "redirect:/board/boardContent?id=" + boardId;
    }

    // --- 댓글 ---

    @PostMapping("/reply/register")
    public String replyRegister(BoardReplyDTO dto,
                                @AuthenticationPrincipal UserDetails user,
                                RedirectAttributes redirectAttributes) {
        if (user == null) return "redirect:/member/memberLogin";

        dto.setMid(user.getUsername());
        boardService.registerReply(dto);
        redirectAttributes.addFlashAttribute("message", "댓글이 등록되었습니다.");
        return "redirect:/board/boardContent?id=" + dto.getBoardId();
    }

    @PostMapping("/reply/delete")
    public String replyDelete(Long replyId, Long boardId, RedirectAttributes rttr) {
        boardService.deleteReply(replyId);
        rttr.addFlashAttribute("message", "댓글이 삭제되었습니다.");
        return "redirect:/board/boardContent?id=" + boardId;
    }

    @PostMapping("/reply/update")
    public String replyUpdate(Long id, Long boardId, String content, RedirectAttributes rttr) {
        boardService.updateReply(id, content);
        rttr.addFlashAttribute("message", "댓글이 수정되었습니다.");
        return "redirect:/board/boardContent?id=" + boardId;
    }

    @PostMapping("/reply/report")
    public String reportReply(
            @RequestParam Long replyId,
            @RequestParam Long boardId, // 리다이렉트용
            @RequestParam ReportReason reason,
            @RequestParam(required = false) String customReason,
            @AuthenticationPrincipal UserDetails userDetails,
            RedirectAttributes rttr) {

        // 로그인한 사용자 이메일 (UserDetails의 Username이 이메일인 경우)
        String email = userDetails.getUsername();

        boardService.reportReply(replyId, email, reason, customReason);

        rttr.addFlashAttribute("message", "댓글 신고가 접수되었습니다.");
        return "redirect:/board/boardContent?id=" + boardId;
    }
}