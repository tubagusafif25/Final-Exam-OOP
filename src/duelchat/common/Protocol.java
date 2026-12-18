package duelchat.common;

import java.io.IOException;

/**
 * The generic communication contract between a {@code duelchat} peer and its
 * remote end.
 *
 * <p>This is the "generic term, not necessarily a Java interface" the exam
 * specification asks us to document: it deliberately says nothing about
 * sockets, threads or Swing. A test double (see {@code duelchat.stubs.MockServer})
 * can implement the very same contract, which is what lets the client be tested
 * without a live server.</p>
 */
public interface Protocol {

    /**
     * Blocks until the next complete frame arrives.
     *
     * @throws IOException      if the transport fails or the peer hung up
     * @throws ProtocolException if the received bytes are not a valid frame
     */
    Message read() throws IOException, ProtocolException;

    /**
     * Encodes and flushes one frame.
     *
     * @throws IOException if the transport fails
     */
    void write(Message message) throws IOException;

    /** Releases the underlying transport. Idempotent. */
    void close() throws IOException;
}
