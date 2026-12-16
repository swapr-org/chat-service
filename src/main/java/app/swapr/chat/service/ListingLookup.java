package app.swapr.chat.service;

import java.util.UUID;

/** What listing-service says about a listing to one caller. */
public sealed interface ListingLookup {

  /** The caller owns the listing. */
  record OwnerView(UUID ownerId, String status) implements ListingLookup {
  }

  /** Another user sees an available listing. */
  record PublicView(UUID ownerId) implements ListingLookup {
  }

  /** The listing does not exist or is not available to the caller. */
  record NotAvailable() implements ListingLookup {
  }
}
