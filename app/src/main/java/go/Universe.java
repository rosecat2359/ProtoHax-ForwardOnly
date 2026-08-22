package go;

// Universe is the root of the gomobile bind generated universe.
public abstract class Universe {
	private Universe() {}

	public static void touch() {}

	private static native void _init();

	static {
		Seq.touch();
		_init();
	}

	public static final class proxyerror extends Exception implements Seq.Proxy, go.error {
		private final int refnum;

		proxyerror(int refnum) {
			super();
			this.refnum = refnum;
			Seq.trackGoRef(refnum, this);
		}

		public native String error();

		@Override
		public String getMessage() {
			return error();
		}

		@Override
		public final int incRefnum() {
			Seq.incGoRef(refnum, this);
			return refnum;
		}
	}
}
