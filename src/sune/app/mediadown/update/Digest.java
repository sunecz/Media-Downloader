package sune.app.mediadown.update;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** @since 00.02.09 */
public final class Digest {
	
	private static final Map<DigestType, MessageDigest> mds = new HashMap<>();
	private static final ByteBuffer buf = ByteBuffer.allocateDirect(8192);
	
	private final DigestType type;
	private final byte[] value;
	
	public Digest(DigestType type, byte[] value) {
		this.type = Objects.requireNonNull(type);
		this.value = Objects.requireNonNull(value);
	}
	
	public DigestType type() {
		return type;
	}
	
	public byte[] value() {
		return value;
	}
	
	private static final MessageDigest messageDigestOf(DigestType type) throws IOException {
		try {
			return mds.computeIfAbsent(type, (t) -> {
				try {
					return MessageDigest.getInstance(t.algorithm());
				} catch(NoSuchAlgorithmException ex) {
					throw new RuntimeException(ex);
				}
			});
		} catch(RuntimeException ex) {
			throw new IOException(ex.getCause());
		}
	}
	
	// Not thread-safe
	public boolean matches(Path path) throws IOException {
		MessageDigest md = messageDigestOf(type);
		
		try(FileChannel channel = FileChannel.open(path, StandardOpenOption.READ)) {
			while(channel.read(buf) != -1) {
				buf.flip();
				md.update(buf);
				buf.clear();
			}
			
			return Arrays.equals(value, md.digest());
		} finally {
			buf.clear();
			md.reset();
		}
	}
}
