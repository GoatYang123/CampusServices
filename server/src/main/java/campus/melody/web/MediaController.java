/*
 * Decompiled with CFR 0.152.
 *
 * Could not load the following classes:
 *  org.springframework.core.io.FileSystemResource
 *  org.springframework.core.io.InputStreamResource
 *  org.springframework.http.CacheControl
 *  org.springframework.http.HttpHeaders
 *  org.springframework.http.HttpStatus
 *  org.springframework.http.HttpStatusCode
 *  org.springframework.http.MediaType
 *  org.springframework.http.ResponseEntity
 *  org.springframework.http.ResponseEntity$BodyBuilder
 *  org.springframework.web.bind.annotation.GetMapping
 *  org.springframework.web.bind.annotation.PathVariable
 *  org.springframework.web.bind.annotation.RequestHeader
 *  org.springframework.web.bind.annotation.RequestMapping
 *  org.springframework.web.bind.annotation.RestController
 */
package campus.melody.web;

import campus.melody.service.MediaStorageService;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.time.Duration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value={"/api/media"})
public class MediaController {
    private final MediaStorageService media;

    public MediaController(MediaStorageService mediaStorageService) {
        this.media = mediaStorageService;
    }

    @GetMapping(value={"/{kind}/{fileName}"})
    public ResponseEntity<?> read(@PathVariable(value="kind") String string, @PathVariable(value="fileName") String string2, @RequestHeader HttpHeaders httpHeaders) throws IOException {
        long[] lArray;
        MediaStorageService.MediaContent mediaContent = this.media.load(string, string2);
        FileSystemResource fileSystemResource = new FileSystemResource(mediaContent.path());
        MediaType mediaType = MediaType.parseMediaType((String)mediaContent.mime());
        CacheControl cacheControl = CacheControl.maxAge((Duration)Duration.ofDays(365L)).cachePublic().immutable();
        if (!mediaContent.mime().startsWith("video/")) {
            return ((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)ResponseEntity.ok().contentType(mediaType).contentLength(mediaContent.size()).cacheControl(cacheControl)).header("X-Content-Type-Options", new String[]{"nosniff"})).header("Content-Disposition", new String[]{"inline"})).body((Object)fileSystemResource);
        }
        String string3 = httpHeaders.getFirst("Range");
        if (string3 == null || string3.isBlank()) {
            return ((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)ResponseEntity.ok().contentType(mediaType).contentLength(mediaContent.size()).cacheControl(cacheControl)).header("X-Content-Type-Options", new String[]{"nosniff"})).header("Accept-Ranges", new String[]{"bytes"})).body((Object)fileSystemResource);
        }
        try {
            lArray = MediaController.parseRange(string3, mediaContent.size());
        }
        catch (IllegalArgumentException illegalArgumentException) {
            return ((ResponseEntity.BodyBuilder)ResponseEntity.status((HttpStatusCode)HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE).header("Content-Range", new String[]{"bytes */" + mediaContent.size()})).build();
        }
        long l = lArray[0];
        long l2 = lArray[1];
        long l3 = l2 - l + 1L;
        RangeInputStream rangeInputStream = new RangeInputStream(Files.newInputStream(mediaContent.path(), new OpenOption[0]), l, l3);
        InputStreamResource inputStreamResource = new InputStreamResource((InputStream)rangeInputStream);
        return ((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)((ResponseEntity.BodyBuilder)ResponseEntity.status((HttpStatusCode)HttpStatus.PARTIAL_CONTENT).contentType(mediaType).contentLength(l3).cacheControl(cacheControl)).header("X-Content-Type-Options", new String[]{"nosniff"})).header("Accept-Ranges", new String[]{"bytes"})).header("Content-Range", new String[]{"bytes " + l + "-" + l2 + "/" + mediaContent.size()})).body((Object)inputStreamResource);
    }

    private static long[] parseRange(String string, long l) {
        long l2;
        long l3;
        if (l <= 0L || !string.startsWith("bytes=") || string.contains(",")) {
            throw new IllegalArgumentException();
        }
        String string2 = string.substring(6).trim();
        int n = string2.indexOf(45);
        if (n < 0) {
            throw new IllegalArgumentException();
        }
        String string3 = string2.substring(0, n).trim();
        String string4 = string2.substring(n + 1).trim();
        if (string3.isEmpty()) {
            long l4 = Long.parseLong(string4);
            if (l4 <= 0L) {
                throw new IllegalArgumentException();
            }
            l3 = Math.max(0L, l - l4);
            l2 = l - 1L;
        } else {
            l3 = Long.parseLong(string3);
            long l5 = l2 = string4.isEmpty() ? l - 1L : Long.parseLong(string4);
        }
        if (l3 < 0L || l3 >= l || l2 < l3) {
            throw new IllegalArgumentException();
        }
        l2 = Math.min(l2, l - 1L);
        return new long[]{l3, l2};
    }

    private static final class RangeInputStream
    extends FilterInputStream {
        private long remaining;

        private RangeInputStream(InputStream inputStream, long l, long l2) throws IOException {
            super(inputStream);
            inputStream.skipNBytes(l);
            this.remaining = l2;
        }

        @Override
        public int read() throws IOException {
            if (this.remaining <= 0L) {
                return -1;
            }
            int n = super.read();
            if (n >= 0) {
                --this.remaining;
            }
            return n;
        }

        @Override
        public int read(byte[] byArray, int n, int n2) throws IOException {
            if (this.remaining <= 0L) {
                return -1;
            }
            int n3 = super.read(byArray, n, (int)Math.min((long)n2, this.remaining));
            if (n3 > 0) {
                this.remaining -= (long)n3;
            }
            return n3;
        }
    }
}
