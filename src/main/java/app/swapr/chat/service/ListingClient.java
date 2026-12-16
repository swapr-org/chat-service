package app.swapr.chat.service;

import app.swapr.chat.exception.ListingServiceUnavailableException;
import java.util.UUID;

/** Asks listing-service about a listing. */
public interface ListingClient {

  /** Looks the listing up with the caller's token. */
  ListingLookup lookup(String bearerToken, UUID listingId) throws ListingServiceUnavailableException;
}
