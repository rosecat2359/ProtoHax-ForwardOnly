package libmitm;

// Redirector decides where a connection should be redirected to.
public interface Redirector {
	String redirect(String destination, long proto, String network, long port);
}
