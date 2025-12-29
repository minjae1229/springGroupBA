package com.example.springGroupBA.repository.pds;

import com.example.springGroupBA.entity.pds.Pds;
import com.example.springGroupBA.entity.pds.PdsReply;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PdsReplyRepository extends JpaRepository<PdsReply, Long> {
    // 게시글에 달린 모든 댓글 조회 (등록순)
    List<PdsReply> findByPdsOrderByRegDateAsc(Pds pds);

    int countByParentId(Long parentId);

    List<PdsReply> findByIsBlindTrueOrderByRegDateDesc();

}
