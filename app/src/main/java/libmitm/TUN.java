package libmitm;

import go.Seq;
import java.util.Arrays;

// TUN is a userspace TUN device backed by the libmitm Go netstack.
public final class TUN implements Seq.Proxy {
	private final int refnum;

	static {
		Libmitm.touch();
	}

	public TUN() {
		refnum = __New();
		Seq.trackGoRef(refnum, this);
	}

	TUN(int refnum) {
		this.refnum = refnum;
		Seq.trackGoRef(refnum, this);
	}

	private static native int __New();

	public native void addLocalIP(String ip);

	public native void close();

	public final native Protector getFdProtector();

	public final native int getFileDescriber();

	public final native long getIPv6Config();

	public final native int getMTU();

	public final native EstablishHandler getTcpEstablishHandler();

	public final native Redirector getTcpRedirector();

	public final native EstablishHandler getUdpEstablishHandler();

	public final native Redirector getUdpRedirector();

	public final native void setFdProtector(Protector protector);

	public final native void setFileDescriber(int fd);

	public final native void setIPv6Config(long config);

	public final native void setMTU(int mtu);

	public final native void setTcpEstablishHandler(EstablishHandler handler);

	public final native void setTcpRedirector(Redirector redirector);

	public final native void setUdpEstablishHandler(EstablishHandler handler);

	public final native void setUdpRedirector(Redirector redirector);

	public native void start() throws Exception;

	@Override
	public boolean equals(Object o) {
		if (o == null || !(o instanceof TUN)) {
			return false;
		}
		TUN that = (TUN) o;
		if (getFileDescriber() != that.getFileDescriber()) {
			return false;
		}
		if (getMTU() != that.getMTU()) {
			return false;
		}
		if (getIPv6Config() != that.getIPv6Config()) {
			return false;
		}
		if (getFdProtector() == null) {
			if (that.getFdProtector() != null) {
				return false;
			}
		} else if (!getFdProtector().equals(that.getFdProtector())) {
			return false;
		}
		if (getTcpRedirector() == null) {
			if (that.getTcpRedirector() != null) {
				return false;
			}
		} else if (!getTcpRedirector().equals(that.getTcpRedirector())) {
			return false;
		}
		if (getUdpRedirector() == null) {
			if (that.getUdpRedirector() != null) {
				return false;
			}
		} else if (!getUdpRedirector().equals(that.getUdpRedirector())) {
			return false;
		}
		if (getTcpEstablishHandler() == null) {
			if (that.getTcpEstablishHandler() != null) {
				return false;
			}
		} else if (!getTcpEstablishHandler().equals(that.getTcpEstablishHandler())) {
			return false;
		}
		if (getUdpEstablishHandler() == null) {
			if (that.getUdpEstablishHandler() != null) {
				return false;
			}
		} else if (!getUdpEstablishHandler().equals(that.getUdpEstablishHandler())) {
			return false;
		}
		return true;
	}

	@Override
	public int hashCode() {
		return Arrays.hashCode(new Object[] {
			getFileDescriber(),
			getMTU(),
			getIPv6Config(),
			getFdProtector(),
			getTcpRedirector(),
			getUdpRedirector(),
			getTcpEstablishHandler(),
			getUdpEstablishHandler()
		});
	}

	@Override
	public String toString() {
		StringBuilder sb = new StringBuilder();
		sb.append("TUN").append("{");
		sb.append("FileDescriber:").append(getFileDescriber()).append(",");
		sb.append("MTU:").append(getMTU()).append(",");
		sb.append("IPv6Config:").append(getIPv6Config()).append(",");
		sb.append("FdProtector:").append(getFdProtector()).append(",");
		sb.append("TcpRedirector:").append(getTcpRedirector()).append(",");
		sb.append("UdpRedirector:").append(getUdpRedirector()).append(",");
		sb.append("TcpEstablishHandler:").append(getTcpEstablishHandler()).append(",");
		sb.append("UdpEstablishHandler:").append(getUdpEstablishHandler()).append(",");
		sb.append("}");
		return sb.toString();
	}

	@Override
	public final int incRefnum() {
		Seq.incGoRef(refnum, this);
		return refnum;
	}
}
