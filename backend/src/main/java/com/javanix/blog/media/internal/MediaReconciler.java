package com.javanix.blog.media.internal;

import com.javanix.blog.BlogProperties;
import com.javanix.blog.media.internal.persistence.MediaAssetRepository;
import com.javanix.blog.media.internal.persistence.MediaCleanupRepository;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Compares the media volume with the database; needed after a restore of either side (docs/media-backup.md) and as a periodic
 * check. Memory stays constant: files are checked one by one against the database and rows are read in pages.
 * <ul>
 *   <li><b>Orphan file</b>: a file no asset row and no cleanup-queue row refers to, older than the minimum age. Deleted only when
 *   {@code blog.media.reconcile-fix} is on.</li>
 *   <li><b>Missing file</b>: an asset row whose display or thumbnail file is not on the volume. Only ever reported: the row is
 *   user data and the file may come back with the next restore of the volume.</li>
 * </ul>
 */
@Component
class MediaReconciler {

    private static final Logger log = LoggerFactory.getLogger(MediaReconciler.class);
    private static final int SAMPLE = 50;
    private static final int PAGE = 500;
    private static final Duration SCRATCH_MAX_AGE = Duration.ofHours(1);

    /** Counts are exact; the lists hold at most 50 examples (file keys / asset ids). */
    record Report(long filesScanned, long rowsScanned, long orphanFiles, long removedFiles, long missingFiles,
            List<String> orphanSample, List<String> missingSample) { }

    private final Path root;
    private final MediaStorage storage;
    private final MediaAssetRepository assets;
    private final MediaCleanupRepository queue;
    private final BlogProperties.Media properties;
    private final Clock clock;
    private final AtomicLong orphanGauge = new AtomicLong();
    private final AtomicLong missingGauge = new AtomicLong();

    MediaReconciler(MediaStorage storage, MediaAssetRepository assets, MediaCleanupRepository queue,
            BlogProperties properties, Clock clock, MeterRegistry meters) {
        this.root = properties.media().root().toAbsolutePath().normalize();
        this.storage = storage;
        this.assets = assets;
        this.queue = queue;
        this.properties = properties.media();
        this.clock = clock;
        meters.gauge("blog.media.reconcile.orphan.files", orphanGauge);
        meters.gauge("blog.media.reconcile.missing.files", missingGauge);
    }

    @Scheduled(fixedDelayString = "${blog.media.reconcile-interval}", initialDelay = 600_000)
    void scheduled() {
        try {
            run(properties.reconcileFix());
        } catch (RuntimeException e) {
            log.warn("media reconciliation failed: {}", e.getClass().getSimpleName());
        }
    }

    /** Scratch files of a crashed or killed request; swept at startup and on every run, whatever the fix mode. */
    @EventListener(ApplicationReadyEvent.class)
    void sweepScratchAtStartup() {
        sweepScratch();
    }

    private void sweepScratch() {
        int swept = storage.sweepTemp(clock.instant().minus(SCRATCH_MAX_AGE));
        if (swept > 0) log.info("removed {} stale scratch files", swept);
    }

    Report run(boolean fix) {
        sweepScratch();
        var cutoff = clock.instant().minus(properties.reconcileMinAge());
        long scanned = 0;
        long orphans = 0;
        long removed = 0;
        var orphanSample = new ArrayList<String>();
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path file : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                String key = root.relativize(file).toString().replace('\\', '/');
                if (key.startsWith(".")) continue; // .tmp scratch files and probes are not media
                scanned++;
                if (referenced(key)) continue;
                if (Files.getLastModifiedTime(file).toInstant().isAfter(cutoff)) continue;
                orphans++;
                if (orphanSample.size() < SAMPLE) orphanSample.add(key);
                if (fix) {
                    try {
                        storage.delete(key);
                        removed++;
                    } catch (IOException | RuntimeException e) {
                        log.warn("could not remove the orphan file {}: {}", key, e.getClass().getSimpleName());
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        long rows = 0;
        long missing = 0;
        var missingSample = new ArrayList<String>();
        var page = PageRequest.of(0, PAGE, Sort.by("fileKey"));
        for (var slice = assets.findAll(page); ; slice = assets.findAll(slice.nextPageable())) {
            for (var asset : slice.getContent()) {
                rows++;
                boolean gone = !storage.exists(asset.getFileKey())
                        || asset.hasThumbnail() && !storage.exists(MediaStorage.thumbnailKey(asset.getFileKey()));
                if (gone) {
                    missing++;
                    if (missingSample.size() < SAMPLE) missingSample.add(asset.getId().getId().toString());
                }
            }
            if (!slice.hasNext()) break;
        }

        orphanGauge.set(orphans - removed);
        missingGauge.set(missing);
        var report = new Report(scanned, rows, orphans, removed, missing, orphanSample, missingSample);
        if (orphans > 0 || missing > 0) {
            log.warn("media reconciliation: {} files, {} rows; {} orphan files ({} removed), {} rows without a file; samples {} / {}",
                    scanned, rows, orphans, removed, missing, orphanSample, missingSample);
        } else {
            log.info("media reconciliation: {} files and {} rows agree", scanned, rows);
        }
        return report;
    }

    /** A file is referenced when its display file is an asset's file key (a thumbnail belongs to its display file) or is queued. */
    private boolean referenced(String key) {
        String display = key.endsWith(".thumb.webp") ? key.substring(0, key.length() - ".thumb.webp".length()) + ".webp" : key;
        return assets.existsByFileKey(display) || queue.existsByFileKey(display);
    }
}
