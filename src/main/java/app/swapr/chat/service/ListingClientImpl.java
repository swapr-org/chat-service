package app.swapr.chat.service;

import app.swapr.chat.dto.ListingSummary;
import app.swapr.chat.exception.ListingServiceUnavailableException;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class ListingClientImpl implements ListingClient {

  private static final String UNAVAILABLE = "Listing lookup is unavailable.";

  private final RestClient restClient;

  ListingClientImpl(RestClient restClient) {
    this.restClient = restClient;
  }

  @Override
  public ListingLookup lookup(String bearerToken, UUID listingId) throws ListingServiceUnavailableException {
    ListingSummary summary;
    try {
      summary = restClient.get()
          .uri("/v1/listings/{id}", listingId)
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
          .retrieve()
          .body(ListingSummary.class);
    } catch (HttpClientErrorException.NotFound e) {
      return new ListingLookup.NotAvailable();
    } catch (RestClientException | IllegalArgumentException e) {
      throw new ListingServiceUnavailableException(UNAVAILABLE);
    }
    if (summary == null || summary.ownerId() == null) {
      throw new ListingServiceUnavailableException(UNAVAILABLE);
    }
    if (summary.status() == null) {
      return new ListingLookup.PublicView(summary.ownerId());
    }
    return new ListingLookup.OwnerView(summary.ownerId(), summary.status());
  }
}
