package campus.melody.web;

import campus.melody.service.SongService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class SongController {
    private final SongService songs;

    public SongController(SongService songs) {
        this.songs = songs;
    }

    @GetMapping("/songs")
    public Map<String, Object> list(@RequestParam(defaultValue = "pending") String filter,
                                    @RequestParam(required = false) String query,
                                    HttpSession session) {
        validateFilter(filter);
        AuthSupport.StudentIdentity student = AuthSupport.optionalStudent(session);
        List<SongDto> result = songs.list(filter, query, student == null ? null : student.hash())
                .stream().map(SongDto::publicView).toList();
        return ApiResponse.ok(result);
    }

    @PostMapping("/songs")
    public Map<String, Object> submit(@Valid @RequestBody SubmitSongRequest body, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        long id = songs.submit(student.hash(), student.name(), body.songName(), body.artist(), body.message());
        return ApiResponse.ok(Map.of("id", id, "message",
                "Request received. It will appear in Up Next after admin approval. / 点歌已提交，审核通过后将进入待播清单。"));
    }

    @PostMapping("/songs/{id}/vote")
    public Map<String, Object> vote(@PathVariable long id, HttpSession session) {
        AuthSupport.StudentIdentity student = AuthSupport.requireStudent(session);
        return ApiResponse.ok(songs.toggleVote(id, student.hash(), student.name()));
    }

    private static void validateFilter(String filter) {
        if (!List.of("all", "pending", "played").contains(filter)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "不支持的歌曲筛选方式");
        }
    }

    public record SubmitSongRequest(
            @NotBlank(message = "请输入歌曲名称") @Size(max = 120, message = "歌曲名称最多 120 个字符") String songName,
            @NotBlank(message = "请输入歌手姓名") @Size(max = 120, message = "歌手姓名最多 120 个字符") String artist,
            @Size(max = 500, message = "留言最多 500 个字符") String message) {
    }
}
