package sune.app.mediadown.update;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;

import sune.app.mediadown.download.DownloadConfiguration;
import sune.app.mediadown.download.FileDownloader;
import sune.app.mediadown.download.InputStreamFactory;
import sune.app.mediadown.event.tracker.DownloadTracker;
import sune.app.mediadown.event.tracker.TrackerManager;
import sune.app.mediadown.net.Web.Request;
import sune.app.mediadown.util.NIO;

/** @since 00.02.09 */
public class ArtifactDownloader extends FileDownloader {
	
	protected final DownloadTracker tracker;
	protected final Path root;
	
	public ArtifactDownloader(TrackerManager trackerManager, Path root) {
		super(trackerManager);
		this.root = Objects.requireNonNull(root);
		this.tracker = new DownloadTracker();
		setTracker(tracker);
	}
	
	protected Path artifactPath(Artifact artifact) {
		return root.resolve(artifact.installPath());
	}
	
	public long download(Artifact artifact) throws Exception {
		Objects.requireNonNull(artifact);
		Path destination = artifactPath(artifact);
		// Never write to the destination directly, so that an interrupted or invalid
		// download cannot leave an incomplete file in place of a working one.
		Path partial = destination.resolveSibling(destination.getFileName() + ".part");
		
		NIO.deleteFile(partial);
		NIO.createDir(destination.getParent());
		
		switch(artifact.encoding()) {
			case GZIP:
				setResponseStreamFactory(InputStreamFactory.GZIP.ofDefault());
				break;
		}
		
		tracker.reset();
		
		try {
			long bytes = start(
				Request.of(artifact.uri()).GET(),
				partial,
				DownloadConfiguration.ofDefault()
			);
			
			// The file must be closed before it can be moved
			closeFile();
			
			if(artifact.size() >= 0L && writtenBytes() != artifact.size()) {
				throw new IOException(
					"Invalid size of " + artifact.installPath()
						+ ": expected " + artifact.size() + ", got " + writtenBytes()
				);
			}
			
			if(!artifact.digest().matches(partial)) {
				throw new IOException("Digest mismatch of " + artifact.installPath());
			}
			
			NIO.moveForce(partial, destination);
			
			if(artifact.executable()) {
				NIO.makeExecutable(destination);
			}
			
			return bytes;
		} catch(Exception ex) {
			try { closeFile(); } catch(IOException unused) { /* Ignore */ }
			try { NIO.deleteFile(partial); } catch(IOException unused) { /* Ignore */ }
			throw ex;
		}
	}
}
