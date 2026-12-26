package campus.melody.service;

import campus.melody.model.AppSettings;
import campus.melody.model.SongWithVotes;
import campus.melody.repository.OperationLogRepository;
import campus.melody.repository.SettingsRepository;
import campus.melody.repository.SongRepository;
import campus.melody.repository.VoteRepository;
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

    public SongService(SongRepository songs, VoteRepository votes, SettingsRepository settings,
            OperationLogRepository logs, NeteaseMusicService music) {
        this.songs = songs;
        this.votes = votes;
        this.settings = settings;
        this.logs = logs;
        this.music = music;
    }

    public List<SongWithVotes> list(String filter, String query, String currentHash) {
        if (query != null && query.length() > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "搜索关键词最多 80 个字符");
        }
        return songs.findPublic(filter, query, currentHash);
    }

    public boolean hasSubmitted(String studentHash) {
        SongSemester semester = SongSemester.current();
        return songs.existsByStudentHashAndPeriod(studentHash, semester.startInclusive(), semester.endExclusive());
    }

    public int semesterSubmissionCount(String studentHash) {
        SongSemester semester = SongSemester.current();
        return songs.countByStudentHashAndPeriod(studentHash, semester.startInclusive(), semester.endExclusive());
    }

    public String submissionReviewStatus(String studentHash) {
        SongSemester semester = SongSemester.current();
        return songs.findReviewStatusByStudentHashAndPeriod(
                studentHash, semester.startInclusive(), semester.endExclusive()).orElse(null);
    }

    @Transactional
    public long submit(String studentHash, String requesterName, String songName,
            String artist, String message, Long neteaseSongId) {
        return submitWithResult(studentHash, requesterName, songName, artist, message, neteaseSongId).id();
    }

    @Transactional
    public SubmitResult submitWithResult(String studentHash, String requesterName, String songName,
            String artist, String message, Long neteaseSongId) {
        if (!settings.get().requestsOpen()) throw requestsClosed();
        NeteaseMusicService.Track track = neteaseSongId == null ? null : music.track(neteaseSongId);
        String verifiedName = track == null ? songName.strip() : track.name();
        String verifiedArtist = track == null ? artist.strip() : track.artist();

        // 锁定设置行，保证并发提交时“读取额度 + 写入”不会被同时越过。
        songs.lockSubmissionSettings();
        AppSettings current = settings.get();
        if (!current.requestsOpen()) throw requestsClosed();
        SongSemester semester = SongSemester.current();
        int used = songs.countByStudentHashAndPeriod(
                studentHash, semester.startInclusive(), semester.endExclusive());
        int limit = current.semesterRequestLimit();
        if (used >= limit) throw quotaExceeded(used, limit);
        try {
            long id = songs.insert(studentHash, requesterName, verifiedName, verifiedArtist,
                    message == null ? "" : message.strip(), neteaseSongId,
                    track == null ? null : track.coverUrl(), track == null ? null : track.durationMs(),
                    current.songReviewRequired());
            logs.add(requesterName, "提交点歌", "#" + id + " " + verifiedName);
            return new SubmitResult(id, current.songReviewRequired() ? "PENDING" : "APPROVED",
                    used + 1, limit, semester.key(), semester.label());
        } catch (DuplicateKeyException error) {
            throw quotaExceeded(used, limit);
        } catch (DataIntegrityViolationException error) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "提交内容过长或格式不正确");
        }
    }

    private static BusinessException requestsClosed() {
        return new BusinessException(HttpStatus.FORBIDDEN, "当前未开放点歌，请关注广播站通知");
    }

    private static BusinessException quotaExceeded(int used, int limit) {
        String message = limit == 1
                ? "你已经提交过歌曲，每位学生每学期仅可点歌一次"
                : "本学期已提交 " + used + " 首歌曲，每人每学期最多可点 " + limit + " 首";
        return new BusinessException(HttpStatus.CONFLICT, message);
    }

    @Transactional
    public VoteResult toggleVote(long songId, String studentHash, String studentName) {
        boolean voted;
        AppSettings current = settings.get();
        if (!current.votesOpen()) throw new BusinessException(HttpStatus.FORBIDDEN, "当前未开放投票");
        if (!songs.isApprovedAndPending(songId)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Only approved songs in Up Next can receive votes / 只能为审核通过的待播歌曲投票");
        }
        if (votes.exists(songId, studentHash)) {
            votes.remove(songId, studentHash);
            voted = false;
        } else {
            try {
                votes.add(songId, studentHash, studentName);
                voted = true;
            } catch (DuplicateKeyException error) {
                voted = true;
            }
        }
        return new VoteResult(songId, votes.count(songId), voted);
    }

    public record VoteResult(long songId, long votes, boolean voted) {
    }

    public record SubmitResult(long id, String reviewStatus, int semesterSubmissionCount,
            int semesterRequestLimit, String semesterKey, String semesterLabel) {
    }
}
