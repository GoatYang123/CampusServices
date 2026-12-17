package campus.melody.service;

import campus.melody.repository.ForumModeratorRepository;
import campus.melody.web.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
public class ForumModeratorService {
    private final ForumModeratorRepository moderators;
    private final StudentService students;
    private final HashService hashes;

    public ForumModeratorService(ForumModeratorRepository moderators, StudentService students, HashService hashes) {
        this.moderators = moderators;
        this.students = students;
        this.hashes = hashes;
    }

    public boolean isModerator(String studentHash) {
        return studentHash != null && moderators.isModerator(studentHash);
    }

    public void requireModerator(String studentHash) {
        if (!isModerator(studentHash)) {
            throw new BusinessException(HttpStatus.FORBIDDEN,
                    "Student moderator permission is required / 需要学生审核员权限");
        }
    }

    public List<StudentForumAccess> studentAccessList() {
        Set<String> moderatorHashes = moderators.findAllHashes();
        return students.list().stream()
                .map(name -> new StudentForumAccess(name, moderatorHashes.contains(hashes.studentHash(name))))
                .toList();
    }

    public StudentForumAccess setModerator(String rawName, boolean enabled, String grantedBy) {
        String name = students.authenticate(rawName)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND,
                        "Student not found on the roster / 学生名单中不存在该学生"));
        String hash = hashes.studentHash(name);
        if (enabled) {
            moderators.grant(hash, name, grantedBy);
        } else {
            moderators.revoke(hash);
        }
        return new StudentForumAccess(name, enabled);
    }

    public void revoke(String rawName) {
        moderators.revoke(hashes.studentHash(rawName));
    }

    public record StudentForumAccess(String name, boolean forumModerator) {
    }
}
