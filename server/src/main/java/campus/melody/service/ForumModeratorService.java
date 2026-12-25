/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.http.HttpStatus
 *  org.springframework.stereotype.Service
 */
package campus.melody.service;

import campus.melody.repository.ForumModeratorRepository;
import campus.melody.repository.VolunteerRepository;
import campus.melody.service.HashService;
import campus.melody.service.StudentService;
import campus.melody.web.BusinessException;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ForumModeratorService {
    private final ForumModeratorRepository moderators;
    private final StudentService students;
    private final HashService hashes;
    private final VolunteerRepository volunteers;

    public ForumModeratorService(ForumModeratorRepository forumModeratorRepository, StudentService studentService, HashService hashService, VolunteerRepository volunteerRepository) {
        this.moderators = forumModeratorRepository;
        this.students = studentService;
        this.hashes = hashService;
        this.volunteers = volunteerRepository;
    }

    public boolean isModerator(String string) {
        return string != null && this.moderators.isModerator(string);
    }

    public boolean isVideoUploader(String string) {
        return string != null && this.moderators.isVideoUploader(string);
    }

    public boolean isSongModerator(String string) {
        return string != null && this.moderators.isSongModerator(string);
    }

    public void requireSongModerator(HttpSession session) {
        // 教师默认拥有点歌审核权限，学生需由管理员单独授权。
        if (session.getAttribute("TEACHER_NAME") != null) return;
        String studentHash = (String)session.getAttribute("STUDENT_HASH");
        if (!this.isSongModerator(studentHash)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "需要点歌审核员权限");
        }
    }

    public void requireModerator(String string) {
        if (!this.isModerator(string)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Student moderator permission is required / \u9700\u8981\u5b66\u751f\u5ba1\u6838\u5458\u6743\u9650");
        }
    }

    public void requireVideoUploader(String string) {
        if (!this.isVideoUploader(string)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "\u60a8\u6ca1\u6709\u6743\u9650\u53d1\u5e03\u89c6\u9891\uff0c\u8bf7\u8054\u7cfb\u7ba1\u7406\u5458");
        }
    }

    public List<StudentForumAccess> studentAccessList() {
        Set<String> set = this.moderators.findAllHashes();
        Set<String> set2 = this.moderators.findAllVideoUploaderHashes();
        Set<String> songModeratorHashes = this.moderators.findAllSongModeratorHashes();
        Set<String> volunteerHashes = this.volunteers.findStudentAccessHashes();
        return this.students.list().stream().map(string -> {
            String string2 = this.hashes.studentHash((String)string);
            return new StudentForumAccess((String)string, set.contains(string2), set2.contains(string2), volunteerHashes.contains(string2), songModeratorHashes.contains(string2));
        }).toList();
    }

    public StudentForumAccess setModerator(String string, boolean bl, String string2) {
        String string3 = this.students.authenticate(string).orElseThrow(this::studentNotFound);
        String string4 = this.hashes.studentHash(string3);
        if (bl) {
            this.moderators.grant(string4, string3, string2);
        } else {
            this.moderators.revoke(string4);
        }
        return new StudentForumAccess(string3, bl, this.isVideoUploader(string4), this.volunteers.hasStudentAccess(string4), this.isSongModerator(string4));
    }

    public StudentForumAccess setVideoUploader(String string, boolean bl, String string2) {
        String string3 = this.students.authenticate(string).orElseThrow(this::studentNotFound);
        String string4 = this.hashes.studentHash(string3);
        if (bl) {
            this.moderators.grantVideoUploader(string4, string3, string2);
        } else {
            this.moderators.revokeVideoUploader(string4);
        }
        return new StudentForumAccess(string3, this.isModerator(string4), bl, this.volunteers.hasStudentAccess(string4), this.isSongModerator(string4));
    }

    public StudentForumAccess setSongModerator(String string, boolean bl, String string2) {
        String string3 = this.students.authenticate(string).orElseThrow(this::studentNotFound);
        String string4 = this.hashes.studentHash(string3);
        if (bl) {
            this.moderators.grantSongModerator(string4, string3, string2);
        } else {
            this.moderators.revokeSongModerator(string4);
        }
        return new StudentForumAccess(string3, this.isModerator(string4), this.isVideoUploader(string4), this.volunteers.hasStudentAccess(string4), bl);
    }

    public void revoke(String string) {
        String string2 = this.hashes.studentHash(string);
        this.moderators.revoke(string2);
        this.moderators.revokeVideoUploader(string2);
        this.moderators.revokeSongModerator(string2);
        this.volunteers.revokeStudentAccess(string2);
    }

    private BusinessException studentNotFound() {
        return new BusinessException(HttpStatus.NOT_FOUND, "Student not found on the roster / \u5b66\u751f\u540d\u5355\u4e2d\u4e0d\u5b58\u5728\u8be5\u5b66\u751f");
    }

    public record StudentForumAccess(String name, boolean forumModerator, boolean videoUploader, boolean volunteer, boolean songModerator) {
    }
}
