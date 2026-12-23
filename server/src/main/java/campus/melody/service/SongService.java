/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.dao.DataIntegrityViolationException
 *  org.springframework.dao.DuplicateKeyException
 *  org.springframework.http.HttpStatus
 *  org.springframework.stereotype.Service
 *  org.springframework.transaction.annotation.Transactional
 */
package campus.melody.service;

import campus.melody.model.AppSettings;
import campus.melody.model.SongWithVotes;
import campus.melody.repository.OperationLogRepository;
import campus.melody.repository.SettingsRepository;
import campus.melody.repository.SongRepository;
import campus.melody.repository.VoteRepository;
import campus.melody.service.NeteaseMusicService;
import campus.melody.web.BusinessException;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SongService {
    private final SongRepository songs;
    private final VoteRepository votes;
    private final SettingsRepository settings;
    private final OperationLogRepository logs;
    private final NeteaseMusicService music;

    public SongService(SongRepository songRepository, VoteRepository voteRepository, SettingsRepository settingsRepository, OperationLogRepository operationLogRepository, NeteaseMusicService neteaseMusicService) {
        this.songs = songRepository;
        this.votes = voteRepository;
        this.settings = settingsRepository;
        this.logs = operationLogRepository;
        this.music = neteaseMusicService;
    }

    public List<SongWithVotes> list(String string, String string2, String string3) {
        if (string2 != null && string2.length() > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "\u641c\u7d22\u5173\u952e\u8bcd\u6700\u591a 80 \u4e2a\u5b57\u7b26");
        }
        return this.songs.findPublic(string, string2, string3);
    }

    public boolean hasSubmitted(String string) {
        return this.songs.existsByStudentHash(string);
    }

    public String submissionReviewStatus(String string) {
        return this.songs.findReviewStatusByStudentHash(string).orElse(null);
    }

    @Transactional
    public long submit(String string, String string2, String string3, String string4, String string5, Long l) {
        if (!this.settings.get().requestsOpen()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "\u5f53\u524d\u672a\u5f00\u653e\u70b9\u6b4c\uff0c\u8bf7\u5173\u6ce8\u5e7f\u64ad\u7ad9\u901a\u77e5");
        }
        NeteaseMusicService.Track track = l == null ? null : this.music.track(l);
        String string6 = track == null ? string3.strip() : track.name();
        String string7 = track == null ? string4.strip() : track.artist();
        try {
            long l2 = this.songs.insert(string, string2, string6, string7, string5 == null ? "" : string5.strip(), l, track == null ? null : track.coverUrl(), track == null ? null : Long.valueOf(track.durationMs()));
            this.logs.add(string2, "\u63d0\u4ea4\u70b9\u6b4c", "#" + l2 + " " + string6);
            return l2;
        }
        catch (DuplicateKeyException duplicateKeyException) {
            throw new BusinessException(HttpStatus.CONFLICT, "\u4f60\u5df2\u7ecf\u63d0\u4ea4\u8fc7\u6b4c\u66f2\uff0c\u6bcf\u4f4d\u5b66\u751f\u4ec5\u53ef\u70b9\u6b4c\u4e00\u6b21");
        }
        catch (DataIntegrityViolationException dataIntegrityViolationException) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "\u63d0\u4ea4\u5185\u5bb9\u8fc7\u957f\u6216\u683c\u5f0f\u4e0d\u6b63\u786e");
        }
    }

    @Transactional
    public VoteResult toggleVote(long l, String string, String string2) {
        boolean bl;
        AppSettings appSettings = this.settings.get();
        if (!appSettings.votesOpen()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "\u5f53\u524d\u672a\u5f00\u653e\u6295\u7968");
        }
        if (!this.songs.isApprovedAndPending(l)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Only approved songs in Up Next can receive votes / \u53ea\u80fd\u4e3a\u5ba1\u6838\u901a\u8fc7\u7684\u5f85\u64ad\u6b4c\u66f2\u6295\u7968");
        }
        if (this.votes.exists(l, string)) {
            this.votes.remove(l, string);
            bl = false;
        } else {
            try {
                this.votes.add(l, string, string2);
                bl = true;
            }
            catch (DuplicateKeyException duplicateKeyException) {
                bl = true;
            }
        }
        return new VoteResult(l, this.votes.count(l), bl);
    }

    public record VoteResult(long songId, long votes, boolean voted) {
    }
}
