package sune.app.mediadown.net;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.Authenticator;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

import sune.app.mediadown.Disposables;
import sune.app.mediadown.entity.ProxyProvider;
import sune.app.mediadown.util.unsafe.Reflection;
import sune.util.ssdf2.SSDCollection;

/** @since 00.02.09 */
public final class Transport {
	
	private Transport() { throw new AssertionError("No instances"); }
	
	public static final int portOf(URI uri) {
		Objects.requireNonNull(uri);
		
		int port;
		if((port = uri.getPort()) == -1) {
			String scheme;
			if((scheme = uri.getScheme()) == null) {
				port = 80;
			} else {
				switch(scheme.toLowerCase(Locale.ROOT)) {
					case "http":  port = 80;  break;
					case "https": port = 443; break;
					default:      port = 80;  break;
				}
			}
		}
		
		return port;
	}
	
	public static final InetSocketAddress socketAddressOf(URI uri) {
		Objects.requireNonNull(uri);
		return InetSocketAddress.createUnresolved(uri.getHost(), portOf(uri));
	}
	
	public static final int PARALLELISM_UNBOUNDED = 0;
	
	private static volatile int maxProxyParallelism = PARALLELISM_UNBOUNDED;
	
	public static final int maxProxyParallelism() {
		return maxProxyParallelism;
	}
	
	public static final void maxProxyParallelism(int parallelism) {
		maxProxyParallelism = Math.max(PARALLELISM_UNBOUNDED, parallelism);
	}
	
	static final int effectiveParallelism(int proxy, int app) {
		proxy = Math.max(PARALLELISM_UNBOUNDED, proxy);
		app = Math.max(PARALLELISM_UNBOUNDED, app);
		
		if(proxy == PARALLELISM_UNBOUNDED) return app;
		if(app == PARALLELISM_UNBOUNDED) return proxy;
		
		return Math.min(proxy, app);
	}
	
	/** Expected lifetime of a connection. A limited proxy evicts shorter-lived ones first. */
	public static enum Longevity {
		
		DEFAULT,
		/** Stays open and is quiet most of the time, e.g. a WebSocket. */
		LONG;
	}
	
	/** A selector that can route connections of a given longevity differently. */
	public static interface LongevityAware {
		
		/** The same proxy (and limit) for the given longevity. */
		ProxySelector withLongevity(Longevity longevity);
	}
	
	/** The selector for the given longevity, the same one if it is not {@link LongevityAware}. */
	public static final ProxySelector proxySelectorFor(ProxySelector selector, Longevity longevity) {
		Objects.requireNonNull(longevity);
		return selector instanceof LongevityAware
					? ((LongevityAware) selector).withLongevity(longevity)
					: selector;
	}
	
	/** A selector whose proxy limits the number of simultaneous connections. */
	public static interface ParallelismAware {

		/** The effective limit, or {@link Transport#PARALLELISM_UNBOUNDED}. */
		int parallelism();
	}

	/**
	 * The number of simultaneous connections the proxy routing the request allows,
	 * or {@link #PARALLELISM_UNBOUNDED}, also when the request is not proxied.
	 */
	public static final int proxyParallelismFor(Web.Request request) {
		ProxyConfiguration configuration = ProxyManager.provider().router().route(request);

		if(configuration == null) {
			return PARALLELISM_UNBOUNDED;
		}

		ProxySelector selector = configuration.selector();
		return selector instanceof ParallelismAware
					? ((ParallelismAware) selector).parallelism()
					: PARALLELISM_UNBOUNDED;
	}

	/** Connections above the {@code parallelism} limit of the proxy are queued, not rejected. */
	public static final ProxySelector proxySelectorOf(URI uriForHttp, URI uriForHttps, int parallelism) {
		return new CommonProxySelector(
			uriForHttp,
			uriForHttps,
			effectiveParallelism(parallelism, maxProxyParallelism),
			Longevity.DEFAULT
		);
	}
	
	private static final boolean isSecure(URI uri) {
		return "https".equalsIgnoreCase(uri.getScheme());
	}
	
	private static final void closeQuietly(Closeable closeable) {
		if(closeable == null) return;
		try { closeable.close(); } catch(IOException ex) {}
	}
	
	public static class ProxyConfiguration {
		
		protected final ProxySelector selector;
		protected final Authenticator authenticator;
		
		public ProxyConfiguration(ProxySelector selector, Authenticator authenticator) {
			this.selector = selector;
			this.authenticator = authenticator;
		}
		
		public ProxySelector selector() { return selector; }
		public Authenticator authenticator() { return authenticator; }
	}
	
	public static interface ProxyRouter {
		
		ProxyConfiguration route(Web.Request request);
	}
	
	public static final class ProxyManager {
		
		private static final ProxyProvider DEFAULT_PROVIDER = DefaultProxyProvider.INSTANCE;
		private static final Map<String, ProxyProvider.Factory> factories = new ConcurrentHashMap<>();
		private static volatile ProxyProvider currentProvider = DEFAULT_PROVIDER;
		
		private ProxyManager() { throw new AssertionError("No instances"); }
		
		public static void register(String className) {
			register(
				ProxyProvider.Factory.class.cast(
					Reflection.newInstance(Reflection.getConstructor(Reflection.getClass(className)))
				)
			);
		}
		
		public static void register(ProxyProvider.Factory factory) {
			Objects.requireNonNull(factory);
			factories.put(factory.name(), factory);
		}
		
		public static void initialize(SSDCollection data) {
			String name = data.getDirectString("name");
			ProxyProvider.Factory factory = factory(name);
			ProxyProvider next = DEFAULT_PROVIDER;
			
			if(factory != null) {
				try {
					SSDCollection settings = data.getDirectCollection("settings", null);
					if(settings == null) settings = SSDCollection.empty();
					next = factory.create(factory.loadSettings(settings));
				} catch(Exception ex) {
					// Ignore for now
				}
			}
			
			ProxyProvider prev = currentProvider;
			currentProvider = next;
			if(prev != next && prev != DEFAULT_PROVIDER) prev.dispose();
		}
		
		public static ProxyProvider.Factory factory(String name) {
			return name != null ? factories.get(name) : null;
		}
		
		public static ProxyProvider provider() { return currentProvider; }
		public static List<ProxyProvider.Factory> factories() { return List.copyOf(factories.values()); }
	}
	
	private static final class Holder {
		
		static final class OfProxyBridgePool {
			
			static final ProxyBridgePool INSTANCE = create();
			
			private static final ProxyBridgePool create() {
				SSLContext sslContext = SSL.Contexts.aiaFetching();
				ProxyBridgePool instance = new ProxyBridgePool(sslContext);
				Disposables.add(instance::close);
				return instance;
			}
		}
	}
	
	private static final class CommonProxySelector extends ProxySelector
			implements LongevityAware, ParallelismAware {
		
		private static final List<Proxy> NO_PROXY_LIST = List.of(Proxy.NO_PROXY);
		
		private final URI uriForHttp;
		private final URI uriForHttps;
		private final int parallelism;
		private final Longevity longevity;
		private final List<Proxy> listForHttp;
		private final List<Proxy> listForHttps;
		
		CommonProxySelector(URI uriForHttp, URI uriForHttps, int parallelism, Longevity longevity) {
			this.uriForHttp   = Objects.requireNonNull(uriForHttp);
			this.uriForHttps  = Objects.requireNonNull(uriForHttps);
			this.parallelism  = parallelism;
			this.longevity    = Objects.requireNonNull(longevity);
			this.listForHttp  = resolveList(uriForHttp, parallelism, longevity);
			this.listForHttps = resolveList(uriForHttps, parallelism, longevity);
		}
		
		@Override
		public int parallelism() {
			return parallelism;
		}

		@Override
		public CommonProxySelector withLongevity(Longevity longevity) {
			return this.longevity == longevity
						? this
						: new CommonProxySelector(uriForHttp, uriForHttps, parallelism, longevity);
		}
		
		private static final List<Proxy> resolveList(URI uri, int parallelism, Longevity longevity) {
			InetSocketAddress address;
			
			// Java's HttpClient doesn't support TLS proxy. The workaround is to route
			// traffic through an additional small forwarding proxy. This proxy accepts
			// any connection, does handshake with the actual configured proxy and then
			// forwards all following traffic.
			// It is also used for a limited proxy, to queue the connections above the limit.
			if(isSecure(uri) || parallelism > 0) {
				address = new InetSocketAddress(
					InetAddress.getLoopbackAddress(),
					Holder.OfProxyBridgePool.INSTANCE.getLocalPort(uri, parallelism, longevity)
				);
			} else {
				address = socketAddressOf(uri);
			}
			
			return List.of(new Proxy(Proxy.Type.HTTP, address));
		}
		
		@Override
		public void connectFailed(URI uri, SocketAddress sa, IOException e) {
			// Ignore
		}
		
		@Override
		public List<Proxy> select(URI uri) {
			switch(uri.getScheme().toLowerCase(Locale.ROOT)) {
				case "http":  return listForHttp;
				case "https": return listForHttps;
				default:      return NO_PROXY_LIST;
			}
		}
	}
	
	/**
	 * Limits simultaneous connections to a proxy, the rest wait in order. HttpClient keeps
	 * idle connections open, so an idle one is closed only when someone is waiting.
	 */
	private static final class ConnectionGate {
		
		static final long QUIET_NANOS = TimeUnit.MILLISECONDS.toNanos(500L);
		/** Safety net for a stuck connection; one awaiting a response is slow, not idle. */
		static final long AWAITING_RESPONSE_NANOS = TimeUnit.SECONDS.toNanos(30L);
		/** Idle time before a non-default link may be evicted; below the connect timeout of a waiter. */
		static final long LONG_GRACE_NANOS = TimeUnit.SECONDS.toNanos(2L);
		
		private final int limit;
		private final Semaphore slots;
		private final AtomicInteger waiting = new AtomicInteger();
		private final Set<Link> idle = ConcurrentHashMap.newKeySet();
		
		ConnectionGate(int limit) {
			this.limit = Math.max(0, limit);
			this.slots = new Semaphore(this.limit, true);
		}
		
		final boolean isBounded() {
			return limit > 0;
		}
		
		final void acquire(Link link) throws IOException, InterruptedException {
			if(isBounded()) {
				waiting.incrementAndGet();
				
				try {
					// Unlike the untimed variant, this honors the fairness
					if(!slots.tryAcquire(0L, TimeUnit.NANOSECONDS)) {
						evictOneIdle();
						slots.acquire();
					}
				} finally {
					waiting.decrementAndGet();
				}
			}
			
			if(!link.hold()) {
				if(isBounded()) slots.release();
				throw new IOException("Connection closed while waiting for a slot");
			}
		}
		
		final void release(Link link, boolean held) {
			idle.remove(link);
			if(held && isBounded()) slots.release();
		}
		
		final void idle(Link link) {
			if(!isBounded()) return;
			
			if(!link.flaggedIdle) {
				link.idleSince = System.nanoTime();
				link.flaggedIdle = true;
			}
			
			idle.add(link);
			
			// Either a waiter sees the flag, or this sees the waiter
			if(link.isClosed()) {
				idle.remove(link);
			} else if(waiting.get() > 0) {
				// Possibly a different link
				evictOneIdle();
			}
		}
		
		final void active(Link link) {
			if(link.flaggedIdle) {
				link.flaggedIdle = false;
				idle.remove(link);
			}
		}
		
		private static final boolean isEvictable(Link link, long now) {
			return link.longevity() == Longevity.DEFAULT
						|| now - link.idleSince >= LONG_GRACE_NANOS;
		}
		
		/** Shorter longevity first, then the least recently active. */
		private static final boolean isEvictedBefore(Link a, Link b) {
			int result = a.longevity().compareTo(b.longevity());
			return result != 0 ? result < 0 : a.lastActivity() - b.lastActivity() < 0L;
		}
		
		private final boolean evictOneIdle() {
			for(;;) {
				long now = System.nanoTime();
				Link victim = null;
				
				for(Link link : idle) {
					if(!isEvictable(link, now)) continue;
					if(victim == null || isEvictedBefore(link, victim)) victim = link;
				}
				
				if(victim == null) {
					return false;
				}
				
				if(idle.remove(victim)) {
					victim.close();
					return true;
				}
				
				// Lost the race, retry
			}
		}
	}
	
	/** State of one bridged connection, shared by both pumps. */
	private static final class Link {
		
		private static final int NEW = 0;
		private static final int HOLDING = 1;
		private static final int CLOSED = 2;
		
		/** Smaller chunks sent to the proxy (e.g. HTTP/2 window updates) are not requests. */
		private static final int CONTROL_CHUNK_MAX = 64;
		
		private final ConnectionGate gate;
		private final Socket downstream;
		private final Longevity longevity;
		private final DeferredOutputStream pending = new DeferredOutputStream();
		private final AtomicInteger state = new AtomicInteger(NEW);
		private final AtomicReference<Thread> connector = new AtomicReference<>();
		
		private volatile Socket upstream;
		private volatile boolean awaitingResponse;
		private volatile long lastActivity = System.nanoTime();
		private volatile long lastRequest = lastActivity;
		volatile boolean flaggedIdle;
		/** Valid only while {@link #flaggedIdle}. */
		volatile long idleSince;
		
		Link(ConnectionGate gate, Socket downstream, Longevity longevity) {
			this.gate = gate;
			this.downstream = downstream;
			this.longevity = longevity;
		}
		
		final Longevity longevity() {
			return longevity;
		}
		
		final long lastActivity() {
			return lastActivity;
		}
		
		/** Delay before checking again whether the idle link has become evictable. */
		final long idleRecheckNanos() {
			return longevity == Longevity.DEFAULT
						? ConnectionGate.AWAITING_RESPONSE_NANOS
						: ConnectionGate.LONG_GRACE_NANOS;
		}
		
		/** The thread to interrupt when the link closes while waiting for a slot. */
		final void connector(Thread thread) {
			connector.set(thread);
		}
		
		final void upstream(Socket upstream) {
			this.upstream = upstream;
			// Closed meanwhile, close() missed this socket
			if(isClosed()) closeQuietly(upstream);
		}
		
		final boolean hold() {
			return state.compareAndSet(NEW, HOLDING);
		}
		
		final boolean isClosed() {
			return state.get() == CLOSED;
		}
		
		final void established() {
			long now = System.nanoTime();
			lastActivity = now;
			if(awaitingResponse) lastRequest = now; // Buffered while waiting
		}
		
		final void attach(OutputStream out) throws IOException {
			pending.attach(out);
		}
		
		final void onRequest(int length) {
			long now = System.nanoTime();
			
			if(length > CONTROL_CHUNK_MAX) {
				lastRequest = now;
				awaitingResponse = true;
			}
			
			lastActivity = now;
			gate.active(this);
		}
		
		final void onResponse() {
			awaitingResponse = false;
			lastActivity = System.nanoTime();
			gate.active(this);
		}
		
		final long idleDeadline() {
			return awaitingResponse
						? lastRequest + ConnectionGate.AWAITING_RESPONSE_NANOS
						: lastActivity + ConnectionGate.QUIET_NANOS;
		}
		
		final void pumpFromClient() {
			try {
				InputStream in = downstream.getInputStream();
				if(gate.isBounded()) in = new ClientInputStream(in, this);
				in.transferTo(pending);
			} catch(IOException ex) {
				// One of the sides closed, ignore.
			} finally {
				// Also ends the wait when the client gives up
				close();
			}
		}
		
		final void pumpFromServer() {
			try {
				Socket socket = upstream;
				InputStream in = socket.getInputStream();
				if(gate.isBounded()) in = new ServerInputStream(in, socket, this, gate);
				in.transferTo(downstream.getOutputStream());
			} catch(IOException ex) {
				// One of the sides closed, ignore.
			} finally {
				close();
			}
		}
		
		final void close() {
			int previous = state.getAndSet(CLOSED);
			
			if(previous == CLOSED) {
				return;
			}
			
			Thread thread = connector.getAndSet(null);
			if(thread != null && previous == NEW) {
				thread.interrupt();
			}
			
			pending.close();
			closeQuietly(downstream);
			closeQuietly(upstream);
			gate.release(this, previous == HOLDING);
		}
	}
	
	/** Buffers the data for the proxy until its connection is ready. */
	private static final class DeferredOutputStream extends OutputStream {
		
		private static final int MAX_BUFFERED = 64 * 1024;
		
		private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
		private OutputStream target;
		private boolean closed;
		
		@Override
		public void write(int b) throws IOException {
			write(new byte[] { (byte) b }, 0, 1);
		}
		
		@Override
		public void write(byte[] b, int off, int len) throws IOException {
			OutputStream out;
			
			synchronized(this) {
				while((out = target) == null) {
					if(closed) {
						throw new IOException("Closed");
					}
					
					if(buffer.size() == 0 || buffer.size() + len <= MAX_BUFFERED) {
						buffer.write(b, off, len);
						return;
					}
					
					// Buffer is full, pause reading from the client
					try {
						wait();
					} catch(InterruptedException ex) {
						Thread.currentThread().interrupt();
						throw new InterruptedIOException();
					}
				}
			}
			
			out.write(b, off, len);
		}
		
		@Override
		public void flush() throws IOException {
			OutputStream out;
			synchronized(this) { out = target; }
			if(out != null) out.flush();
		}
		
		synchronized void attach(OutputStream out) throws IOException {
			if(closed) {
				throw new IOException("Closed");
			}
			
			buffer.writeTo(out);
			buffer.reset();
			target = out;
			notifyAll();
		}
		
		@Override
		public synchronized void close() {
			closed = true;
			notifyAll();
		}
	}
	
	/** Reports the client's traffic to the link. */
	private static final class ClientInputStream extends FilterInputStream {
		
		private final Link link;
		
		ClientInputStream(InputStream in, Link link) {
			super(in);
			this.link = link;
		}
		
		@Override
		public int read() throws IOException {
			byte[] b = new byte[1];
			return read(b, 0, 1) < 0 ? -1 : b[0] & 0xff;
		}
		
		@Override
		public int read(byte[] b, int off, int len) throws IOException {
			int read = in.read(b, off, len);
			if(read > 0) link.onRequest(read);
			return read;
		}
	}
	
	/** Reports the proxy's traffic to the link, and its silence to the gate. */
	private static final class ServerInputStream extends FilterInputStream {
		
		private final Socket socket;
		private final Link link;
		private final ConnectionGate gate;
		private int armed = -1;
		
		ServerInputStream(InputStream in, Socket socket, Link link, ConnectionGate gate) {
			super(in);
			this.socket = socket;
			this.link = link;
			this.gate = gate;
		}
		
		private final void arm(long nanos) throws IOException {
			int millis = (int) Math.min(Math.max(1L, TimeUnit.NANOSECONDS.toMillis(nanos) + 1L), Integer.MAX_VALUE);
			
			if(millis != armed) {
				socket.setSoTimeout(millis);
				armed = millis;
			}
		}
		
		@Override
		public int read() throws IOException {
			byte[] b = new byte[1];
			return read(b, 0, 1) < 0 ? -1 : b[0] & 0xff;
		}
		
		@Override
		public int read(byte[] b, int off, int len) throws IOException {
			long wait = link.idleDeadline() - System.nanoTime();
			
			for(;;) {
				if(wait <= 0L) {
					gate.idle(link);
					// Keep watching, a request may follow or the grace period may end
					wait = link.idleRecheckNanos();
				}
				
				arm(wait);
				
				try {
					int read = in.read(b, off, len);
					if(read > 0) link.onResponse();
					return read;
				} catch(SocketTimeoutException ex) {
					// Client traffic may have moved the deadline
					wait = link.idleDeadline() - System.nanoTime();
				}
			}
		}
	}
	
	private static abstract class ProxyBridge implements AutoCloseable {
		
		protected final String upstreamHost;
		protected final int upstreamPort;
		
		// A port per longevity, created on demand, sharing the gate. The longevity can't be read
		// from the tunneled TLS, so the client chooses it by port.
		private final Map<Longevity, ServerSocket> servers = new EnumMap<>(Longevity.class);
		private final List<Thread> serverThreads = new ArrayList<>();
		private final ConnectionGate gate;
		private final ExecutorService executor;
		private volatile boolean running = true;
		
		protected ProxyBridge(String upstreamHost, int upstreamPort, int parallelism) throws IOException {
			this.upstreamHost = Objects.requireNonNull(upstreamHost);
			this.upstreamPort = upstreamPort;
			this.gate = new ConnectionGate(parallelism);
			this.executor = Executors.newCachedThreadPool(new BridgeThreadFactory());
		}
		
		/** Additional setup of the proxy connection, e.g. the TLS handshake. */
		protected Socket secure(Socket socket) throws IOException {
			return socket;
		}
		
		protected final void start() throws IOException {
			try {
				listen(Longevity.DEFAULT);
			} catch(IOException ex) {
				close();
				throw ex;
			}
		}
		
		private final synchronized ServerSocket listen(Longevity longevity) throws IOException {
			ServerSocket server = servers.get(longevity);
			
			if(server == null) {
				if(!running) {
					throw new IOException("Closed");
				}
				
				server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
				servers.put(longevity, server);
				
				ServerSocket serverRef = server;
				Thread thread = new Thread(
					() -> serverLoop(serverRef, longevity),
					"Web.ProxyBridge.ServerThread-" + longevity
				);
				thread.setDaemon(true);
				thread.start();
				serverThreads.add(thread);
			}
			
			return server;
		}
		
		private final void serverLoop(ServerSocket server, Longevity longevity) {
			while(running) {
				try {
					Socket client = server.accept();
					try {
						executor.submit(() -> handleConnection(client, longevity));
					} catch(RejectedExecutionException ex) {
						closeQuietly(client); // Shutting down
					}
				} catch(IOException ex) {
					// Ignore
				}
			}
		}
		
		private final Socket connectUpstream(Link link) throws IOException {
			int timeout = (int) Math.min(Web.defaultConnectTimeout().toMillis(), Integer.MAX_VALUE);
			Socket socket = new Socket();
			link.upstream(socket); // Lets close() abort connecting
			
			socket.setTcpNoDelay(true);
			socket.connect(new InetSocketAddress(upstreamHost, upstreamPort), timeout);
			
			socket.setSoTimeout(timeout); // Bounds the handshake
			Socket secured = secure(socket);
			link.upstream(secured);
			secured.setSoTimeout(0);
			
			return secured;
		}
		
		private final void handleConnection(Socket downstream, Longevity longevity) {
			Link link = new Link(gate, downstream, longevity);
			link.connector(Thread.currentThread());
			
			try {
				downstream.setTcpNoDelay(true);
				
				// Read from the client right away to notice it giving up while queued
				submitPump(link::pumpFromClient, link);
				gate.acquire(link);
				
				Socket upstream = connectUpstream(link);
				link.established();
				submitPump(link::pumpFromServer, link);
				link.attach(upstream.getOutputStream());
			} catch(InterruptedException ex) {
				Thread.currentThread().interrupt();
				link.close(); // Shutting down
			} catch(IOException ex) {
				link.close(); // Setup failed, exit.
			} finally {
				link.connector(null);
			}
		}
		
		private final void submitPump(Runnable pump, Link link) {
			try {
				executor.submit(pump);
			} catch(RejectedExecutionException ex) {
				link.close();
			}
		}
		
		@Override
		public void close() {
			List<Thread> threads;
			
			synchronized(this) {
				running = false;
				servers.values().forEach(Transport::closeQuietly);
				threads = List.copyOf(serverThreads);
			}
			
			executor.shutdownNow();
			
			for(Thread thread : threads) {
				try {
					thread.join(Duration.ofSeconds(5).toMillis());
				} catch(InterruptedException ex) {
					Thread.currentThread().interrupt();
				}
			}
		}
		
		public int getLocalPort(Longevity longevity) {
			try {
				return listen(longevity).getLocalPort();
			} catch(IOException ex) {
				throw new UncheckedIOException(ex);
			}
		}
		
		private static final class BridgeThreadFactory implements ThreadFactory {
			
			private final String namePrefix = "Web.ProxyBridge.Thread-";
			private final AtomicInteger nextId = new AtomicInteger();
			
			@Override
			public Thread newThread(Runnable r) {
				String name = namePrefix + nextId.getAndIncrement();
				Thread thread = new Thread(null, r, name, 0, false);
				thread.setDaemon(true);
				return thread;
			}
		}
	}
	
	private static final class PlainProxyBridge extends ProxyBridge {
		
		private PlainProxyBridge(String upstreamHost, int upstreamPort, int parallelism) throws IOException {
			super(upstreamHost, upstreamPort, parallelism);
		}
		
		public static final PlainProxyBridge of(URI uri, int parallelism) throws IOException {
			Objects.requireNonNull(uri);
			
			PlainProxyBridge bridge = new PlainProxyBridge(uri.getHost(), portOf(uri), parallelism);
			bridge.start();
			return bridge;
		}
	}
	
	private static final class TLSProxyBridge extends ProxyBridge {
		
		private final SSLSocketFactory sslSocketFactory;
		
		private TLSProxyBridge(
			String upstreamHost,
			int upstreamPort,
			int parallelism,
			SSLSocketFactory sslSocketFactory
		) throws IOException {
			super(upstreamHost, upstreamPort, parallelism);
			this.sslSocketFactory = Objects.requireNonNull(sslSocketFactory);
		}
		
		public static final TLSProxyBridge of(URI uri, int parallelism, SSLContext sslContext) throws IOException {
			Objects.requireNonNull(uri);
			Objects.requireNonNull(sslContext);
			
			TLSProxyBridge bridge = new TLSProxyBridge(
				uri.getHost(),
				portOf(uri),
				parallelism,
				sslContext.getSocketFactory()
			);
			
			bridge.start();
			return bridge;
		}
		
		@Override
		protected Socket secure(Socket socket) throws IOException {
			SSLSocket upstream = (SSLSocket) sslSocketFactory.createSocket(socket, upstreamHost, upstreamPort, true);
			
			// Enforce hostname verification against the proxy's certificate - raw SSLSocket
			// doesn't do this by default.
			SSLParameters params = upstream.getSSLParameters();
			params.setEndpointIdentificationAlgorithm("HTTPS");
			upstream.setSSLParameters(params);
			
			upstream.startHandshake();
			return upstream;
		}
	}
	
	private static final class ProxyBridgePool implements AutoCloseable {
		
		private final SSLContext sslContext;
		private final Map<Key, ProxyBridge> bridges = new ConcurrentHashMap<>();
		
		public ProxyBridgePool(SSLContext sslContext) {
			this.sslContext = Objects.requireNonNull(sslContext);
		}
		
		private final ProxyBridge createBridge(Key key) {
			return key.createBridge(sslContext);
		}
		
		@Override
		public void close() {
			bridges.values().forEach(ProxyBridge::close);
			bridges.clear();
		}
		
		public int getLocalPort(URI uri, int parallelism, Longevity longevity) {
			return bridges.computeIfAbsent(Key.of(uri, parallelism), this::createBridge).getLocalPort(longevity);
		}
		
		private static final class Key {
			
			private final String key;
			private final URI uri;
			private final int parallelism;
			
			private Key(String key, URI uri, int parallelism) {
				this.key = key;
				this.uri = uri;
				this.parallelism = parallelism;
			}
			
			static final Key of(URI uri, int parallelism) {
				String key = uri.getScheme() + "://" + uri.getHost() + ":" + portOf(uri) + "#" + parallelism;
				return new Key(key, uri, parallelism);
			}
			
			final ProxyBridge createBridge(SSLContext sslContext) {
				try {
					return isSecure(uri)
								? TLSProxyBridge.of(uri, parallelism, sslContext)
								: PlainProxyBridge.of(uri, parallelism);
				} catch(IOException ex) {
					throw new UncheckedIOException(ex);
				}
			}
			
			@Override public int hashCode() { return key.hashCode(); }
			@Override public boolean equals(Object o) { return o instanceof Key && key.equals(((Key) o).key); }
		}
	}
	
	private static final class DefaultProxyProvider implements ProxyProvider {
		
		static final DefaultProxyProvider INSTANCE = new DefaultProxyProvider();
		
		private final ProxyRouter router;
		private DefaultProxyProvider() { router = new Router(); }
		@Override public ProxyRouter router() { return router; }
		
		static final class Router implements ProxyRouter {
			
			@Override public ProxyConfiguration route(Web.Request request) { return null; }
		}
	}
}
