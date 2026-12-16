package app.swapr.chat.exception;

/** Thrown when the listing lookup cannot be completed, carrying the detail to report. */
public class ListingServiceUnavailableException extends RuntimeException {

  /** Creates the exception with the detail shown to the caller. */
  public ListingServiceUnavailableException(String detail) {
    super(detail);
  }
}
