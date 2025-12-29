package com.example.springGroupBA.dto.pds;

import com.example.springGroupBA.entity.pds.PdsFile;
import lombok.*;

import java.text.DecimalFormat;

@Getter
@Setter
@ToString
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PdsFileDto {

    private Long id;
    private Long pdsId; // 어느 게시글의 파일인지 식별하기 위한 ID

    private String originalFileName;
    private String saveFileName;
    private long fileSize;
    private int downloadCount;

    public String getFileSizeStr() {
        double size = (double) fileSize;
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int unitIndex = 0;

        while (size >= 1024 && unitIndex < units.length - 1) {
            size /= 1024;
            unitIndex++;
        }

        // 소수점 2자리까지 표시 (#.##)
        DecimalFormat df = new DecimalFormat("#.##");
        return df.format(size) + " " + units[unitIndex];
    }

    // 게시글 상세 보기에서 첨부파일 리스트를 보여줄 때 사용
    public static PdsFileDto entityToDto(PdsFile pdsFile) {
        return PdsFileDto.builder()
                .id(pdsFile.getId())
                .pdsId(pdsFile.getPds().getId()) // Pds 객체에서 ID만 추출
                .originalFileName(pdsFile.getOriginalFileName())
                .saveFileName(pdsFile.getSaveFileName())
                .fileSize(pdsFile.getFileSize())
                .downloadCount(pdsFile.getDownloadCount())
                .build();
    }
}