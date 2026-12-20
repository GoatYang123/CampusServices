/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.http.HttpSession
 *  jakarta.validation.Valid
 *  jakarta.validation.constraints.NotBlank
 *  jakarta.validation.constraints.Positive
 *  jakarta.validation.constraints.Size
 *  org.springframework.http.HttpStatus
 *  org.springframework.web.bind.annotation.GetMapping
 *  org.springframework.web.bind.annotation.PathVariable
 *  org.springframework.web.bind.annotation.PostMapping
 *  org.springframework.web.bind.annotation.RequestBody
 *  org.springframework.web.bind.annotation.RequestMapping
 *  org.springframework.web.bind.annotation.RequestParam
 *  org.springframework.web.bind.annotation.RestController
 */
package campus.melody.web;

import campus.melody.service.SongService;
import campus.melody.web.ApiResponse;
import campus.melody.web.AuthSupport;
import campus.melody.web.BusinessException;
import campus.melody.web.SongDto;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value={"/api"})
public class SongController {
    private final SongService songs;

    public SongController(SongService songService) {
        this.songs = songService;
    }

    @GetMapping(value={"/songs"})
    public Map<String, Object> list(@RequestParam(name="filter", defaultValue="pending") String string, @RequestParam(name="query", required=false) String string2, HttpSession httpSession) {
        SongController.validateFilter(string);
        AuthSupport.StudentIdentity studentIdentity = AuthSupport.optionalStudent(httpSession);
        List<SongDto> list = this.songs.list(string, string2, studentIdentity == null ? null : studentIdentity.hash()).stream().map(SongDto::publicView).toList();
        return ApiResponse.ok(list);
    }

    @PostMapping(value={"/songs"})
    public Map<String, Object> submit(@Valid @RequestBody SubmitSongRequest submitSongRequest, HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = AuthSupport.requireStudent(httpSession);
        long l = this.songs.submit(studentIdentity.hash(), studentIdentity.name(), submitSongRequest.songName(), submitSongRequest.artist(), submitSongRequest.message(), submitSongRequest.neteaseSongId());
        return ApiResponse.ok(Map.of("id", l, "message", "Request received. It will appear in Up Next after admin approval. / \u70b9\u6b4c\u5df2\u63d0\u4ea4\uff0c\u5ba1\u6838\u901a\u8fc7\u540e\u5c06\u8fdb\u5165\u5f85\u64ad\u6e05\u5355\u3002"));
    }

    @PostMapping(value={"/songs/{id}/vote"})
    public Map<String, Object> vote(@PathVariable("id") long l, HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = AuthSupport.requireStudent(httpSession);
        return ApiResponse.ok(this.songs.toggleVote(l, studentIdentity.hash(), studentIdentity.name()));
    }

    private static void validateFilter(String string) {
        if (!List.of("all", "pending", "played").contains(string)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "\u4e0d\u652f\u6301\u7684\u6b4c\u66f2\u7b5b\u9009\u65b9\u5f0f");
        }
    }

    public record SubmitSongRequest(@NotBlank(message="\u8bf7\u8f93\u5165\u6b4c\u66f2\u540d\u79f0") @Size(max=120, message="\u6b4c\u66f2\u540d\u79f0\u6700\u591a 120 \u4e2a\u5b57\u7b26") @NotBlank(message="\u8bf7\u8f93\u5165\u6b4c\u66f2\u540d\u79f0") @Size(max=120, message="\u6b4c\u66f2\u540d\u79f0\u6700\u591a 120 \u4e2a\u5b57\u7b26") String songName, @NotBlank(message="\u8bf7\u8f93\u5165\u6b4c\u624b\u59d3\u540d") @Size(max=120, message="\u6b4c\u624b\u59d3\u540d\u6700\u591a 120 \u4e2a\u5b57\u7b26") @NotBlank(message="\u8bf7\u8f93\u5165\u6b4c\u624b\u59d3\u540d") @Size(max=120, message="\u6b4c\u624b\u59d3\u540d\u6700\u591a 120 \u4e2a\u5b57\u7b26") String artist, @Size(max=500, message="\u7559\u8a00\u6700\u591a 500 \u4e2a\u5b57\u7b26") @Size(max=500, message="\u7559\u8a00\u6700\u591a 500 \u4e2a\u5b57\u7b26") String message, @Positive(message="\u7f51\u6613\u4e91\u6b4c\u66f2\u7f16\u53f7\u65e0\u6548") @Positive(message="\u7f51\u6613\u4e91\u6b4c\u66f2\u7f16\u53f7\u65e0\u6548") Long neteaseSongId) {
    }
}
