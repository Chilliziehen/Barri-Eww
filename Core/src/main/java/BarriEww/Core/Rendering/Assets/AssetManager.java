package BarriEww.Core.Rendering.Assets;

import BarriEww.Core.Rendering.Foundation.CancellationToken;
import BarriEww.Core.Rendering.Foundation.RenderingErrorCode;
import BarriEww.Core.Rendering.Foundation.RenderingFailure;
import BarriEww.Core.Rendering.Foundation.RenderingOperationException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * @note ThreadSafety: Coordination-thread only for request, reload, publish, snapshot, release and
 * close. Loading workers read sources, decode content and publish completions; they never mutate a
 * record. Leases and snapshots are closed by their owners.
 * Owns asset identity, versions, pins and load state. It owns no GPU object: residency and physical
 * retention stay with the Native resource owner.
 */
public final class AssetManager implements AutoCloseable {
    private static final int m_completion_offer_timeout_milliseconds = 50;

    private final Map<AssetType, AssetSource> m_sources;
    private final Map<AssetType, AssetDecoder> m_decoders;
    private final ExecutorService m_loading_executor;
    private final int m_maximum_asset_count;
    private final int m_maximum_source_bytes;
    private final int m_maximum_dependency_depth;
    private final BlockingQueue<AssetLoadCompletion> m_completions;
    private final Map<AssetIdentifier, AssetRecord> m_records = new LinkedHashMap<>();
    private final Thread m_owner_thread;
    private boolean m_is_closed;

    /**
     * @param Map<AssetType, AssetSource> sources Source per asset type
     * @param Map<AssetType, AssetDecoder> decoders Decoder per asset type; pairs must match sources
     * @param ExecutorService loadingExecutor Executor that runs load workers
     * @param int completionCapacity Bounded completion queue capacity; positive
     * @param int maximumAssetCount Maximum tracked assets; positive
     * @param int maximumSourceBytes Maximum bytes read for one asset; positive
     * @param int maximumDependencyDepth Maximum dependency depth; positive
     * @throws IllegalArgumentException When source and decoder sets differ or a capacity is not
     *         positive
     */
    public AssetManager(Map<AssetType, AssetSource> sources,
                        Map<AssetType, AssetDecoder> decoders,
                        ExecutorService loadingExecutor, int completionCapacity,
                        int maximumAssetCount, int maximumSourceBytes,
                        int maximumDependencyDepth) {
        m_sources = Map.copyOf(Objects.requireNonNull(sources, "sources"));
        m_decoders = Map.copyOf(Objects.requireNonNull(decoders, "decoders"));
        if (!m_sources.keySet().equals(m_decoders.keySet())) {
            throw new IllegalArgumentException(
                    "Every asset type needs exactly one source and one decoder");
        }
        if (completionCapacity <= 0 || maximumAssetCount <= 0 || maximumSourceBytes <= 0
                || maximumDependencyDepth <= 0) {
            throw new IllegalArgumentException("Asset manager capacities must be positive");
        }
        m_loading_executor = Objects.requireNonNull(loadingExecutor, "loadingExecutor");
        m_completions = new ArrayBlockingQueue<>(completionCapacity);
        m_maximum_asset_count = maximumAssetCount;
        m_maximum_source_bytes = maximumSourceBytes;
        m_maximum_dependency_depth = maximumDependencyDepth;
        m_owner_thread = Thread.currentThread();
    }

    /**
     * @param AssetIdentifier assetIdentifier Asset to request
     * @param AssetType assetType Expected asset type
     * @return AssetLease Lease holding a published version, or a pending lease
     * @throws RenderingOperationException When the registry is closed, the budget is exhausted, the
     *         type differs, or the executor rejects the work
     */
    public AssetLease request(AssetIdentifier assetIdentifier, AssetType assetType)
            throws RenderingOperationException {
        requireCoordinationThread();
        if (m_is_closed) {
            throw failure(RenderingErrorCode.STALE_HANDLE, "request", "manager is closed");
        }
        Objects.requireNonNull(assetIdentifier, "assetIdentifier");
        Objects.requireNonNull(assetType, "assetType");
        AssetRecord record = m_records.get(assetIdentifier);
        if (record != null && record.getType() != assetType) {
            throw failure(RenderingErrorCode.TYPE_MISMATCH, "request",
                    "asset type differs from the registered type");
        }
        if (record == null) {
            if (m_records.size() >= m_maximum_asset_count) {
                throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "request",
                        "asset count budget is exhausted");
            }
            record = new AssetRecord(assetIdentifier, assetType);
            m_records.put(assetIdentifier, record);
            submitLoad(record);
        }
        record.retainReference();
        return new AssetLease(this, assetIdentifier, record.getRequestGeneration(),
                record.getPublishedVersion());
    }

    /**
     * @param AssetIdentifier assetIdentifier Asset to reload
     * @throws RenderingOperationException When the asset is unknown or the manager is closed
     */
    public void reload(AssetIdentifier assetIdentifier) throws RenderingOperationException {
        requireCoordinationThread();
        if (m_is_closed) {
            throw failure(RenderingErrorCode.STALE_HANDLE, "reload", "manager is closed");
        }
        AssetRecord record = requireRecord(assetIdentifier, "reload");
        CancellationToken previousCancellation = record.getLoadCancellation();
        if (previousCancellation != null) {
            previousCancellation.requestCancellation();
        }
        record.clearCancellation();
        submitLoad(record);
        record.setLoadState(AssetLoadState.RELOADING);
    }

    /**
     * @param AssetIdentifier assetIdentifier Asset that receives generated content
     * @param AssetContent content Complete immutable content
     * @return AssetVersionReference Published version reference
     * @throws RenderingOperationException When the manager is closed, the type differs, a
     *         dependency is unpublished, a dependency cycle exists, or a version cannot advance
     */
    public AssetVersionReference publishGeneratedAsset(AssetIdentifier assetIdentifier,
                                                       AssetContent content)
            throws RenderingOperationException {
        requireCoordinationThread();
        if (m_is_closed) {
            throw failure(RenderingErrorCode.STALE_HANDLE, "publishGeneratedAsset",
                    "manager is closed");
        }
        Objects.requireNonNull(assetIdentifier, "assetIdentifier");
        Objects.requireNonNull(content, "content");
        AssetRecord record = m_records.get(assetIdentifier);
        if (record == null) {
            if (m_records.size() >= m_maximum_asset_count) {
                throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "publishGeneratedAsset",
                        "asset count budget is exhausted");
            }
            record = new AssetRecord(assetIdentifier, content.getAssetType());
            m_records.put(assetIdentifier, record);
        } else if (record.getType() != content.getAssetType()) {
            throw failure(RenderingErrorCode.TYPE_MISMATCH, "publishGeneratedAsset",
                    "content type differs from the registered type");
        }
        List<AssetVersionReference> dependencyReferences = new ArrayList<>();
        for (AssetIdentifier dependencyIdentifier : content.getDependencies()) {
            AssetRecord dependencyRecord = m_records.get(dependencyIdentifier);
            if (dependencyRecord == null || dependencyRecord.getPublishedVersion() == null) {
                throw failure(RenderingErrorCode.UNINITIALIZED_READ, "publishGeneratedAsset",
                        "dependency is not published: " + dependencyIdentifier);
            }
            dependencyReferences.add(dependencyRecord.getPublishedVersion().getReference());
        }
        requireAcyclicDependency(assetIdentifier, content.getDependencies(),
                new LinkedHashSet<>(), 0);
        long contentVersion = record.advanceContentVersion();
        AssetVersionReference versionReference =
                new AssetVersionReference(assetIdentifier, contentVersion);
        AssetVersion assetVersion = new AssetVersion(versionReference, content,
                dependencyReferences);
        CancellationToken previousCancellation = record.getLoadCancellation();
        if (previousCancellation != null) {
            previousCancellation.requestCancellation();
        }
        record.clearCancellation();
        record.setPublishedVersion(assetVersion);
        record.setWaitingCandidate(null);
        record.setLoadState(AssetLoadState.PUBLISHED);
        record.beginRequestGeneration();
        return versionReference;
    }

    /**
     * @param int maximumCompletionCount Maximum completions to process; positive
     * @return int Number of completions processed
     * @throws RenderingOperationException When a completion cannot be published
     */
    public int publishCompletedLoads(int maximumCompletionCount)
            throws RenderingOperationException {
        requireCoordinationThread();
        if (maximumCompletionCount <= 0) {
            throw new IllegalArgumentException("maximumCompletionCount must be positive");
        }
        int processedCount = 0;
        while (processedCount < maximumCompletionCount) {
            AssetLoadCompletion completion = m_completions.poll();
            if (completion == null) {
                break;
            }
            processedCount++;
            AssetRecord record = m_records.get(completion.getAssetIdentifier());
            if (record == null
                    || record.getRequestGeneration() != completion.getRequestGeneration()) {
                continue;
            }
            if (completion.getFailure() != null) {
                record.setLastFailure(completion.getFailure());
                record.setLoadState(AssetLoadState.FAILED);
                continue;
            }
            DecodedAssetCandidate candidate = completion.getCandidate();
            if (!candidate.getAssetIdentifier().equals(record.getIdentifier())
                    || candidate.getContent().getAssetType() != record.getType()) {
                record.setLoadState(AssetLoadState.FAILED);
                record.setLastFailure(new RenderingFailure(RenderingErrorCode.TYPE_MISMATCH,
                        null, 0L, null, "publishCompletedLoads",
                        "candidate identity or type differs", null));
                continue;
            }
            publishCandidate(record, candidate);
        }
        return processedCount;
    }

    /**
     * @param Collection<AssetIdentifier> requiredAssets Assets the execution needs
     * @return AssetSnapshot Immutable version set with its leases
     * @throws RenderingOperationException When an asset or a dependency version is unpublished
     */
    public AssetSnapshot snapshot(Collection<AssetIdentifier> requiredAssets)
            throws RenderingOperationException {
        requireCoordinationThread();
        if (m_is_closed) {
            throw failure(RenderingErrorCode.STALE_HANDLE, "snapshot", "manager is closed");
        }
        Map<AssetIdentifier, AssetVersion> selectedVersions = new LinkedHashMap<>();
        List<AssetLease> leases = new ArrayList<>();
        for (AssetIdentifier assetIdentifier : requiredAssets) {
            collectVersions(assetIdentifier, selectedVersions, leases, new LinkedHashSet<>(), 0);
        }
        return new AssetSnapshot(selectedVersions, leases, this);
    }

    /**
     * @param AssetIdentifier assetIdentifier Asset to inspect
     * @return AssetLoadState Current observable load state
     */
    public AssetLoadState getLoadState(AssetIdentifier assetIdentifier) {
        AssetRecord record = m_records.get(assetIdentifier);
        return record == null ? AssetLoadState.UNREQUESTED : record.getLoadState();
    }

    /**
     * @return int Number of tracked assets
     */
    public int getTrackedAssetCount() {
        return m_records.size();
    }

    /**
     * @return boolean Whether the manager refuses further work
     */
    public boolean isClosed() {
        return m_is_closed;
    }

    /**
     * @note ThreadSafety: Idempotent on the coordination thread.
     * Cancels outstanding loads, drains completions and releases manager references. It never
     * destroys Native objects, which retire through the physical resource protocol.
     */
    @Override
    public void close() {
        requireCoordinationThread();
        if (m_is_closed) {
            return;
        }
        m_is_closed = true;
        for (AssetRecord record : m_records.values()) {
            CancellationToken cancellation = record.getLoadCancellation();
            if (cancellation != null) {
                cancellation.requestCancellation();
            }
        }
        m_loading_executor.shutdown();
        m_completions.clear();
        m_records.clear();
    }

    void release(AssetLease assetLease) {
        requireCoordinationThread();
        if (assetLease.owner() != this) {
            throw new IllegalArgumentException("Lease belongs to another asset manager");
        }
        AssetRecord record = m_records.get(assetLease.getAssetIdentifier());
        if (record == null) {
            return;
        }
        AssetVersion selectedVersion = assetLease.selectedVersion();
        if (selectedVersion != null) {
            long contentVersion = selectedVersion.getReference().getContentVersion();
            Integer leaseCount = record.getVersionLeaseCounts().get(contentVersion);
            if (leaseCount != null) {
                if (leaseCount <= 1) {
                    record.getVersionLeaseCounts().remove(contentVersion);
                    record.getPinnedVersions().remove(contentVersion);
                } else {
                    record.getVersionLeaseCounts().put(contentVersion, leaseCount - 1);
                }
            }
        } else if (record.getRetainedReferences() > 0) {
            record.releaseReference();
        }
        if (record.getRetainedReferences() == 0 && record.getVersionLeaseCounts().isEmpty()
                && record.getPublishedVersion() != null) {
            record.setLoadState(AssetLoadState.RELEASE_REQUESTED);
        }
    }

    private void publishCandidate(AssetRecord record, DecodedAssetCandidate candidate)
            throws RenderingOperationException {
        List<AssetVersionReference> dependencyReferences = new ArrayList<>();
        boolean allDependenciesPublished = true;
        for (AssetIdentifier dependencyIdentifier : candidate.getContent().getDependencies()) {
            AssetRecord dependencyRecord = m_records.get(dependencyIdentifier);
            if (dependencyRecord == null) {
                request(dependencyIdentifier, candidate.getContent().getAssetType()).close();
                allDependenciesPublished = false;
                continue;
            }
            if (dependencyRecord.getPublishedVersion() == null) {
                allDependenciesPublished = false;
                continue;
            }
            dependencyReferences.add(dependencyRecord.getPublishedVersion().getReference());
        }
        if (!allDependenciesPublished) {
            record.setWaitingCandidate(candidate);
            record.setLoadState(AssetLoadState.WAITING_DEPENDENCIES);
            return;
        }
        requireAcyclicDependency(record.getIdentifier(), candidate.getContent().getDependencies(),
                new LinkedHashSet<>(), 0);
        long contentVersion = record.advanceContentVersion();
        AssetVersionReference versionReference =
                new AssetVersionReference(record.getIdentifier(), contentVersion);
        record.setPublishedVersion(new AssetVersion(versionReference, candidate.getContent(),
                dependencyReferences));
        record.setWaitingCandidate(null);
        record.setLastFailure(null);
        record.setLoadState(AssetLoadState.PUBLISHED);
    }

    private void submitLoad(AssetRecord record) throws RenderingOperationException {
        long requestGeneration = record.beginRequestGeneration();
        CancellationToken cancellationToken = record.beginCancellation();
        record.setLoadState(AssetLoadState.QUEUED);
        try {
            m_loading_executor.execute(() -> loadWorker(record.getIdentifier(), record.getType(),
                    requestGeneration, cancellationToken));
        } catch (RejectedExecutionException rejection) {
            record.setLoadState(AssetLoadState.FAILED);
            throw failure(RenderingErrorCode.ALLOCATION_FAILED, "request",
                    "loading executor rejected the work");
        }
    }

    private void loadWorker(AssetIdentifier assetIdentifier, AssetType assetType,
                            long requestGeneration, CancellationToken cancellationToken) {
        AssetSource assetSource = m_sources.get(assetType);
        AssetDecoder assetDecoder = m_decoders.get(assetType);
        if (assetSource == null || assetDecoder == null) {
            publishCompletion(new AssetLoadCompletion(assetIdentifier, requestGeneration, null,
                    new RenderingFailure(RenderingErrorCode.UNSUPPORTED_CAPABILITY, null, 0L,
                            null, "loadWorker", "no source or decoder for " + assetType, null)),
                    cancellationToken);
            return;
        }
        try {
            byte[] sourceBytes = assetSource.read(assetIdentifier, cancellationToken);
            if (sourceBytes == null || sourceBytes.length == 0
                    || sourceBytes.length > m_maximum_source_bytes) {
                throw new IOException("source bytes are empty or exceed the byte budget");
            }
            if (cancellationToken.isCancellationRequested()) {
                return;
            }
            DecodedAssetCandidate candidate =
                    assetDecoder.decode(assetIdentifier, sourceBytes, cancellationToken);
            if (candidate == null) {
                throw new IOException("decoder returned no candidate");
            }
            publishCompletion(new AssetLoadCompletion(assetIdentifier, requestGeneration,
                    candidate, null), cancellationToken);
        } catch (IOException | RuntimeException loadingFailure) {
            publishCompletion(new AssetLoadCompletion(assetIdentifier, requestGeneration, null,
                    new RenderingFailure(RenderingErrorCode.ALLOCATION_FAILED, null, 0L, null,
                            "loadWorker", String.valueOf(loadingFailure.getMessage()),
                            loadingFailure)), cancellationToken);
        }
    }

    private void publishCompletion(AssetLoadCompletion completion,
                                   CancellationToken cancellationToken) {
        while (!cancellationToken.isCancellationRequested()) {
            try {
                if (m_completions.offer(completion, m_completion_offer_timeout_milliseconds,
                        TimeUnit.MILLISECONDS)) {
                    return;
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void collectVersions(AssetIdentifier assetIdentifier,
                                 Map<AssetIdentifier, AssetVersion> selectedVersions,
                                 List<AssetLease> leases, Set<AssetIdentifier> visitedIdentifiers,
                                 int currentDepth) throws RenderingOperationException {
        if (currentDepth > m_maximum_dependency_depth) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "snapshot",
                    "dependency depth budget exceeded");
        }
        if (!visitedIdentifiers.add(assetIdentifier)) {
            throw failure(RenderingErrorCode.DEPENDENCY_CYCLE, "snapshot",
                    "dependency cycle detected at " + assetIdentifier);
        }
        if (selectedVersions.containsKey(assetIdentifier)) {
            return;
        }
        AssetRecord record = m_records.get(assetIdentifier);
        if (record == null || record.getPublishedVersion() == null) {
            throw failure(RenderingErrorCode.UNINITIALIZED_READ, "snapshot",
                    "asset has no published version: " + assetIdentifier);
        }
        AssetVersion assetVersion = record.getPublishedVersion();
        selectedVersions.put(assetIdentifier, assetVersion);
        record.getPinnedVersions().put(assetVersion.getReference().getContentVersion(),
                assetVersion);
        record.getVersionLeaseCounts().merge(assetVersion.getReference().getContentVersion(), 1,
                Integer::sum);
        leases.add(new AssetLease(this, assetIdentifier, record.getRequestGeneration(),
                assetVersion));
        for (AssetVersionReference dependencyReference : assetVersion.getDependencies()) {
            collectVersions(dependencyReference.getAssetIdentifier(), selectedVersions, leases,
                    visitedIdentifiers, currentDepth + 1);
        }
    }

    private void requireAcyclicDependency(AssetIdentifier assetIdentifier,
                                          List<AssetIdentifier> dependencies,
                                          Set<AssetIdentifier> visitedIdentifiers, int depth)
            throws RenderingOperationException {
        if (depth > m_maximum_dependency_depth) {
            throw failure(RenderingErrorCode.BUDGET_EXCEEDED, "publish",
                    "dependency depth budget exceeded");
        }
        if (!visitedIdentifiers.add(assetIdentifier)) {
            throw failure(RenderingErrorCode.DEPENDENCY_CYCLE, "publish",
                    "dependency cycle detected at " + assetIdentifier);
        }
        for (AssetIdentifier dependencyIdentifier : dependencies) {
            if (dependencyIdentifier.equals(assetIdentifier)) {
                throw failure(RenderingErrorCode.DEPENDENCY_CYCLE, "publish",
                        "asset depends on itself");
            }
            AssetRecord dependencyRecord = m_records.get(dependencyIdentifier);
            if (dependencyRecord != null && dependencyRecord.getPublishedVersion() != null) {
                requireAcyclicDependency(dependencyIdentifier,
                        dependencyRecord.getPublishedVersion().getContent().getDependencies(),
                        visitedIdentifiers, depth + 1);
            }
        }
    }

    private AssetRecord requireRecord(AssetIdentifier assetIdentifier, String operationName)
            throws RenderingOperationException {
        AssetRecord record = m_records.get(assetIdentifier);
        if (record == null) {
            throw failure(RenderingErrorCode.STALE_HANDLE, operationName, "asset is unknown");
        }
        return record;
    }

    private void requireCoordinationThread() {
        if (Thread.currentThread() != m_owner_thread) {
            throw new IllegalStateException(
                    "Asset manager operations must run on the coordination thread");
        }
    }

    private RenderingOperationException failure(RenderingErrorCode errorCode,
                                                String operationName, String detail) {
        return new RenderingOperationException(new RenderingFailure(errorCode, null, 0L, null,
                operationName, detail, null));
    }
}
