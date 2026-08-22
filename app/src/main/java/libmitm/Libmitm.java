package libmitm;

import go.Seq;

// Libmitm is the root class of the libmitm Go binding.
public abstract class Libmitm {
	private Libmitm() {}

	private static native void _init();

	static {
		Seq.touch();
		_init();
	}

	public static void touch() {}

	public static final long IPv6Disable = 2L;
	public static final long IPv6Enable = 1L;
	public static final long IPv6Only = 0L;

	public static final class proxyProtector implements Seq.Proxy, Protector {
		private final int refnum;

		proxyProtector(int refnum) {
			this.refnum = refnum;
			Seq.trackGoRef(refnum, this);
		}

		@Override
		public final int incRefnum() {
			Seq.incGoRef(refnum, this);
			return refnum;
		}

		@Override
		public native boolean protect(int fd);
	}

	public static final class proxyRedirector implements Seq.Proxy, Redirector {
		private final int refnum;

		proxyRedirector(int refnum) {
			this.refnum = refnum;
			Seq.trackGoRef(refnum, this);
		}

		@Override
		public final int incRefnum() {
			Seq.incGoRef(refnum, this);
			return refnum;
		}

		@Override
		public native String redirect(String destination, long proto, String network, long port);
	}

	public static final class proxyEstablishHandler implements Seq.Proxy, EstablishHandler {
		private final int refnum;

		proxyEstablishHandler(int refnum) {
			this.refnum = refnum;
			Seq.trackGoRef(refnum, this);
		}

		@Override
		public final int incRefnum() {
			Seq.incGoRef(refnum, this);
			return refnum;
		}

		@Override
		public native void handle(String source, String destination);
	}
}
