package com.example.springGroupBA.repository.board;

import com.example.springGroupBA.entity.board.BoardVote;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BoardVoteRepository extends JpaRepository<BoardVote, Long> {

    // 중복 투표 방지 확인
    boolean existsByBoardIdAndMid(Long boardId, String mid);

    // [추가] 게시글 삭제 시 해당 게시글의 투표 기록 삭제
    void deleteByBoardId(Long boardId);
}