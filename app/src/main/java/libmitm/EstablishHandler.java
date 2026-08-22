package libmitm;

// EstablishHandler handles established MITM connections.
public interface EstablishHandler {
	void handle(String source, String destination);
}
