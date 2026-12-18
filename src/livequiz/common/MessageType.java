package livequiz.common;

/**
 * Every message type in the liveQuiz protocol. The protocol table in the report
 * lists the fields each one carries; {@link Message} holds those fields.
 */
public enum MessageType {
    // --- connection (both directions)
    HELLO,          // client -> server: role, version
    WELCOME,        // server -> client: serverName, version
    PING,           // client -> server: heartbeat every 5 s
    PONG,           // server -> client: heartbeat reply
    ERROR,          // server -> client: code, message
    BYE,            // either way: clean disconnect

    // --- quiz library (host only)
    QUIZ_LIST,      // host -> server
    QUIZZES,        // server -> host: quizzes[]
    QUIZ_GET,       // host -> server: id
    QUIZ,           // server -> host: quiz
    QUIZ_SAVE,      // host -> server: quiz
    QUIZ_SAVED,     // server -> host: id
    QUIZ_DELETE,    // host -> server: id
    QUIZ_DELETED,   // server -> host: id

    // --- history (host only)
    HISTORY,        // host -> server
    GAMES,          // server -> host: games[]
    EXPORT_CSV,     // host -> server: gameId
    CSV,            // server -> host: fileName, text

    // --- room set-up
    CREATE_ROOM,    // host -> server: quizId
    ROOM_CREATED,   // server -> host: pin, hostToken, quizTitle, questionCount
    JOIN,           // player -> server: pin, name
    JOINED,         // server -> player: pin, token, playerId, name, quizTitle
    REJOIN,         // client -> server: pin, token (host or player)
    LOBBY,          // server -> room: players[]
    ROOM_CLOSED,    // server -> room: reason

    // --- game flow
    START,          // host -> server
    NEXT,           // host -> server
    END,            // host -> server
    COUNTDOWN,      // server -> room: seconds, index, total
    QUESTION,       // server -> room: index, total, text, options[], limitMs, remainingMs
    ANSWER,         // player -> server: index, choice
    ANSWER_ACK,     // server -> player: index, choice
    ANSWER_COUNT,   // server -> host: answered, total
    REVEAL,         // server -> room: correct, counts[], (player) yourChoice, points, streak, score
    LEADERBOARD,    // server -> room: rows[], yourRank, yourScore, last
    PODIUM,         // server -> room: ranking[], yourRank
    PAUSED,         // server -> room: reason, graceMs
    RESUMED,        // server -> room

    // --- social
    CHAT,           // either way: from, text
    REACT           // either way: from, emoji
}
