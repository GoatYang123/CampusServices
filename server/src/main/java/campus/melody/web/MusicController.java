/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  jakarta.servlet.http.HttpSession
 *  org.springframework.http.HttpStatus
 *  org.springframework.web.bind.annotation.GetMapping
 *  org.springframework.web.bind.annotation.PostMapping
 *  org.springframework.web.bind.annotation.RequestMapping
 *  org.springframework.web.bind.annotation.RequestParam
 *  org.springframework.web.bind.annotation.RestController
 */
package campus.melody.web;

import campus.melody.service.NeteaseMusicService;
import campus.melody.web.ApiResponse;
import campus.melody.web.AuthSupport;
import campus.melody.web.BusinessException;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value={"/api/music/netease"})
public class MusicController {
    private static final String NETEASE_COOKIE = "NETEASE_ACCOUNT_COOKIE";
    private static final String NETEASE_NICKNAME = "NETEASE_ACCOUNT_NICKNAME";
    private static final String NETEASE_QR_KEY = "NETEASE_QR_KEY";
    private final NeteaseMusicService music;

    public MusicController(NeteaseMusicService neteaseMusicService) {
        this.music = neteaseMusicService;
    }

    @GetMapping(value={"/search"})
    public Map<String, Object> search(@RequestParam(name="query") String string, HttpSession httpSession) {
        String string2;
        AuthSupport.requireStudent(httpSession);
        String string3 = string2 = string == null ? "" : string.strip();
        if (string2.isEmpty() || string2.length() > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Enter 1\u201380 characters to search / \u8bf7\u8f93\u5165 1\u201380 \u4e2a\u5b57\u7b26\u641c\u7d22\u6b4c\u66f2");
        }
        List<NeteaseMusicService.Track> list = this.music.search(string2);
        return ApiResponse.ok(list);
    }

    @GetMapping(value={"/play-url"})
    public Map<String, Object> playUrl(@RequestParam(name="id") long l, HttpSession httpSession) {
        AuthSupport.requireStudent(httpSession);
        if (l <= 0L) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Invalid NetEase song ID / \u7f51\u6613\u4e91\u6b4c\u66f2\u7f16\u53f7\u65e0\u6548");
        }
        String string = (String)httpSession.getAttribute(NETEASE_COOKIE);
        return ApiResponse.ok(this.music.playUrl(l, string));
    }

    @GetMapping(value={"/lyrics"})
    public Map<String, Object> lyrics(@RequestParam(name="id") long l, HttpSession httpSession) {
        AuthSupport.requireStudent(httpSession);
        if (l <= 0L) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Invalid NetEase song ID / \u7f51\u6613\u4e91\u6b4c\u66f2\u7f16\u53f7\u65e0\u6548");
        }
        return ApiResponse.ok(this.music.lyrics(l));
    }

    @GetMapping(value={"/account"})
    public Map<String, Object> account(HttpSession httpSession) {
        AuthSupport.requireStudent(httpSession);
        String string = (String)httpSession.getAttribute(NETEASE_COOKIE);
        String string2 = (String)httpSession.getAttribute(NETEASE_NICKNAME);
        return ApiResponse.ok(Map.of("connected", string != null, "nickname", string2 == null ? "" : string2));
    }

    @PostMapping(value={"/account/qr"})
    public Map<String, Object> createQr(HttpSession httpSession) {
        AuthSupport.requireStudent(httpSession);
        NeteaseMusicService.QrLogin qrLogin = this.music.createQrLogin();
        httpSession.setAttribute(NETEASE_QR_KEY, (Object)qrLogin.key());
        return ApiResponse.ok(Map.of("qrImage", qrLogin.qrImage()));
    }

    @PostMapping(value={"/account/qr/status"})
    public Map<String, Object> checkQr(HttpSession httpSession) {
        AuthSupport.requireStudent(httpSession);
        String string = (String)httpSession.getAttribute(NETEASE_QR_KEY);
        if (string == null) {
            throw new BusinessException(HttpStatus.CONFLICT, "Create a NetEase QR code first / \u8bf7\u5148\u521b\u5efa\u7f51\u6613\u4e91\u767b\u5f55\u4e8c\u7ef4\u7801");
        }
        NeteaseMusicService.QrStatus qrStatus = this.music.checkQrLogin(string);
        if (qrStatus.code() == 803) {
            httpSession.setAttribute(NETEASE_COOKIE, (Object)qrStatus.cookie());
            httpSession.setAttribute(NETEASE_NICKNAME, (Object)qrStatus.nickname());
            httpSession.removeAttribute(NETEASE_QR_KEY);
        }
        return ApiResponse.ok(Map.of("code", qrStatus.code(), "connected", qrStatus.code() == 803, "nickname", qrStatus.nickname()));
    }

    @PostMapping(value={"/account/logout"})
    public Map<String, Object> logoutAccount(HttpSession httpSession) {
        AuthSupport.requireStudent(httpSession);
        httpSession.removeAttribute(NETEASE_COOKIE);
        httpSession.removeAttribute(NETEASE_NICKNAME);
        httpSession.removeAttribute(NETEASE_QR_KEY);
        return ApiResponse.ok(Map.of("connected", false));
    }
}
