/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.http.HttpSession
 *  org.springframework.web.bind.annotation.PostMapping
 *  org.springframework.web.bind.annotation.RequestMapping
 *  org.springframework.web.bind.annotation.RequestParam
 *  org.springframework.web.bind.annotation.RestController
 *  org.springframework.web.multipart.MultipartFile
 */
package campus.melody.web;

import campus.melody.service.MediaStorageService;
import campus.melody.web.ApiResponse;
import campus.melody.web.AuthSupport;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(value={"/api/profile"})
public class AvatarController {
    private final MediaStorageService media;

    public AvatarController(MediaStorageService mediaStorageService) {
        this.media = mediaStorageService;
    }

    @PostMapping(value={"/avatar"}, consumes={"multipart/form-data"})
    public Map<String, Object> update(@RequestParam(value="file") MultipartFile multipartFile, HttpSession httpSession) {
        AuthSupport.StudentIdentity studentIdentity = AuthSupport.requireStudent(httpSession);
        String string = this.media.updateAvatar(studentIdentity.hash(), multipartFile);
        return ApiResponse.ok(Map.of("avatarUrl", string));
    }
}
