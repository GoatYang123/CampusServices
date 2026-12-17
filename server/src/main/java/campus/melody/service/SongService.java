package campus.melody.service;

import campus.melody.model.AppSettings;
import campus.melody.model.SongWithVotes;
import campus.melody.repository.OperationLogRepository;
import campus.melody.repository.SettingsRepository;
import campus.melody.repository.SongRepository;
import campus.melody.repository.VoteRepository;
import campus.melody.web.BusinessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SongService {
    private final SongRepository songs;
    private final VoteRepository votes;
    private final SettingsRepository settings;
    private final OperationLogRepository logs;

    public SongService(SongRepository songs, VoteRepository votes,
                       SettingsRepository settings, OperationLogRepository logs) {
        this.songs = songs;
        this.votes = votes;
        this.settings = settings;
        this.logs = logs;
    }

    public List<SongWithVotes> list(String filter, String query, String currentStudentHash) {
        if (query != null && query.length() > 80) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "搜索关键词最多 80 个字符");
        }
        return songs.findPublic(filter, query, currentStudentHash);
    }

    public boolean hasSubmitted(String studentHash) {
        return songs.existsByStudentHash(studentHash);
    }

    @Transactional
    public long submit(String studentHash, String requesterName,
                       String songName, String artist, String message) {
        if (!settings.get().requestsOpen()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "当前未开放点歌，请关注广播站通知");
        }
        try {
            long id = songs.insert(studentHash, requesterName, songName.strip(), artist.strip(),
                    message == null ? "" : message.strip());
            logs.add(requesterName, "提交点歌", "#" + id + " " + songName.strip());
            return id;
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(HttpStatus.CONFLICT, "你已经提交过歌曲，每位学生仅可点歌一次");
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "提交内容过长或格式不正确");
        }
    }

    @Transactional
    public VoteResult toggleVote(long songId, String studentHash, String requesterName) {
        AppSettings currentSettings = settings.get();
        if (!currentSettings.votesOpen()) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "当前未开放投票");
        }
        if (!songs.isApprovedAndPending(songId)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                    "Only approved songs in Up Next can receive votes / 只能为审核通过的待播歌曲投票");
        }
        boolean voted;
        if (votes.exists(songId, studentHash)) {
            votes.remove(songId, studentHash);
            voted = false;
        } else {
            try {
                votes.add(songId, studentHash, requesterName);
                voted = true;
            } catch (DuplicateKeyException ex) {
                voted = true;
            }
        }
        return new VoteResult(songId, votes.count(songId), voted);
    }

    public record VoteResult(long songId, long votes, boolean voted) {
    }
}
