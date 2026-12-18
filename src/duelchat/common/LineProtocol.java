package duelchat.common;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * The production {@link Protocol}: UTF-8, newline-delimited frames over a TCP
 * socket.
 *
 * <p>Reading is character-by-character behind a hard {@link Constants#MAX_FRAME}
 * limit so a peer cannot make the reader allocate an unbounded string by
 * withholding the newline. Writing is synchronised because several threads may
 * push messages at the same connection (e.g. the chat broadcaster and the game
 * session).</p>
 */
public final class LineProtocol implements Protocol {

    private final Socket socket;
    private final BufferedReader in;
    private final BufferedWriter out;
    private volatile boolean closed;

    public LineProtocol(Socket socket) throws IOException {
        this.socket = socket;
        this.in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.out = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
    }

    @Override
    public Message read() throws IOException, ProtocolException {
        String line = readLine();
        if (line == null) {
            // Peer performed an orderly shutdown: a normal, expected event.
            throw new EOFException("Connection closed by peer");
        }
        return LineCodec.decode(line);
    }

    @Override
    public synchronized void write(Message message) throws IOException {
        if (closed) {
            throw new IOException("Connection already closed");
        }
        out.write(LineCodec.encode(message));
        out.write('\n');
        out.flush();
    }

    @Override
    public void close() throws IOException {
        closed = true;
        socket.close();
    }

    /**
     * Reads one line, discarding {@code \r} and refusing frames longer than
     * {@link Constants#MAX_FRAME}.
     *
     * @return the line without its terminator, or {@code null} at end of stream
     */
    private String readLine() throws IOException, ProtocolException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') {
                return sb.toString();
            }
            if (c == '\r') {
                continue;
            }
            if (sb.length() >= Constants.MAX_FRAME) {
                throw new ProtocolException("Frame exceeds " + Constants.MAX_FRAME + " characters");
            }
            sb.append((char) c);
        }
        return sb.length() == 0 ? null : sb.toString();
    }
}
