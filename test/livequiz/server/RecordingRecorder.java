package livequiz.server;

import java.util.ArrayList;
import java.util.List;

/** Test stub for {@link GameRecorder}: keeps results in memory instead of a database. */
public final class RecordingRecorder implements GameRecorder {

    public final List<GameResult> results = new ArrayList<>();

    @Override
    public synchronized void record(GameResult result) {
        results.add(result);
    }
}
