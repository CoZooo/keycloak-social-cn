package com.cozooo.keycloak.socialcn.protocol;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.net.URI;
import java.io.IOException;

final class RecordingTransport implements HttpTransport {
    final List<URI> requests = new ArrayList<>();
    final Deque<Object> responses = new ArrayDeque<>();
    void enqueue(String body) { responses.add(new Response(200, body)); }
    void enqueue(Response response) { responses.add(response); }
    void enqueue(Exception failure) { responses.add(failure); }
    @Override public Response get(URI uri) throws IOException, InterruptedException {
        requests.add(uri);
        Object next = responses.removeFirst();
        if (next instanceof IOException e) throw e;
        if (next instanceof InterruptedException e) throw e;
        if (next instanceof RuntimeException e) throw e;
        return (Response) next;
    }
}
