package app.swapr.chat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withUnauthorizedRequest;

import app.swapr.chat.exception.ListingServiceUnavailableException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ListingClientImplTest {

  private static final String OWNER_VIEW =
      """
      {"id":"%s","ownerId":"%s","status":"WITHDRAWN","title":"Bike","valueBand":"LOW"}
      """;
  private static final String PUBLIC_VIEW =
      """
      {"id":"%s","ownerId":"%s","title":"Bike","city":{"name":"Oslo"}}
      """;

  private final UUID listingId = UUID.randomUUID();
  private final UUID ownerId = UUID.randomUUID();

  private MockRestServiceServer server;
  private ListingClient listingClient;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("http://listing-service");
    server = MockRestServiceServer.bindTo(builder).build();
    listingClient = new ListingClientImpl(builder.build());
  }

  @Test
  void missingServiceUrlMeansUnavailable() {
    ListingClient unconfigured = new ListingClientImpl(RestClient.builder().baseUrl("").build());

    assertThatThrownBy(() -> unconfigured.lookup("caller-token", listingId))
        .isInstanceOf(ListingServiceUnavailableException.class);
  }

  @Test
  void ownerViewCarriesStatusAndForwardsCallerToken() {
    server.expect(requestTo("http://listing-service/v1/listings/" + listingId))
        .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer caller-token"))
        .andRespond(withSuccess(OWNER_VIEW.formatted(listingId, ownerId), MediaType.APPLICATION_JSON));

    assertThat(listingClient.lookup("caller-token", listingId))
        .isEqualTo(new ListingLookup.OwnerView(ownerId, "WITHDRAWN"));
    server.verify();
  }

  @Test
  void publicViewHasOnlyTheOwner() {
    server.expect(requestTo("http://listing-service/v1/listings/" + listingId))
        .andRespond(withSuccess(PUBLIC_VIEW.formatted(listingId, ownerId), MediaType.APPLICATION_JSON));

    assertThat(listingClient.lookup("t", listingId)).isEqualTo(new ListingLookup.PublicView(ownerId));
  }

  @Test
  void notFoundMeansNotAvailable() {
    server.expect(requestTo("http://listing-service/v1/listings/" + listingId)).andRespond(withResourceNotFound());

    assertThat(listingClient.lookup("t", listingId)).isInstanceOf(ListingLookup.NotAvailable.class);
  }

  @Test
  void otherErrorsAndEmptyBodiesBecomeUnavailable() {
    server.expect(requestTo("http://listing-service/v1/listings/" + listingId)).andRespond(withServerError());
    server.expect(requestTo("http://listing-service/v1/listings/" + listingId)).andRespond(withUnauthorizedRequest());
    server.expect(requestTo("http://listing-service/v1/listings/" + listingId)).andRespond(withNoContent());

    for (int attempt = 0; attempt < 3; attempt++) {
      assertThatThrownBy(() -> listingClient.lookup("t", listingId))
          .isInstanceOf(ListingServiceUnavailableException.class);
    }
  }
}
