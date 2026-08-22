package libmitm;

// Protector protects a socket file descriptor from the VPN tunnel.
public interface Protector {
	boolean protect(int fd);
}
