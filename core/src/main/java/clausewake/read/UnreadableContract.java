package clausewake.read;

/** The file cannot be compared. The message says why and what to try. */
public class UnreadableContract extends Exception {
  private static final long serialVersionUID = 1L;

  public UnreadableContract(String message) {
    super(message);
  }

  public UnreadableContract(String message, Throwable cause) {
    super(message, cause);
  }
}
