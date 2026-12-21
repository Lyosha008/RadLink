package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicLong;

final class ScriptLoopControl {
    private static final String MARKER_KEY = "__radlink_loop_marker";
    private static final AtomicLong NEXT_LOOP_ID = new AtomicLong();

    enum Kind {
        FOR,
        FOR_EACH_ENTITY,
        FOR_EACH_BLOCK,
        WHILE,
        DO_WHILE
    }

    enum Command {
        BREAK,
        CONTINUE
    }

    record Signal(String loopId, Command command) {
    }

    record Marker(String event, String loopId) {
    }

    static final class Frame {
        private final String id;
        private final Kind kind;
        private final int ownerDepth;

        private Frame(String id, Kind kind, int ownerDepth) {
            this.id = id;
            this.kind = kind;
            this.ownerDepth = ownerDepth;
        }

        String id() {
            return id;
        }

        Kind kind() {
            return kind;
        }

        int ownerDepth() {
            return ownerDepth;
        }
    }

    static final class State {
        private final Deque<Frame> frames = new ArrayDeque<>();
        private int executionDepth;
        private Signal signal;

        int executionDepth() {
            return executionDepth;
        }

        void enterExecution() {
            executionDepth++;
        }

        void exitExecution() {
            executionDepth--;
        }

        Frame push(Kind kind) {
            return push(kind, newId());
        }

        Frame push(Kind kind, String id) {
            Frame frame = new Frame(id, kind, executionDepth);
            frames.push(frame);
            return frame;
        }

        Frame nearest() {
            return frames.peek();
        }

        Frame find(String id) {
            for (Frame frame : frames) {
                if (frame.id.equals(id)) return frame;
            }
            return null;
        }

        boolean request(Command command) {
            Frame frame = nearest();
            if (frame == null || signal != null) return false;
            signal = new Signal(frame.id, command);
            return true;
        }

        Signal signal() {
            return signal;
        }

        Command consume(Frame frame) {
            if (frame == null || signal == null || !frame.id.equals(signal.loopId())) return null;
            Command command = signal.command();
            signal = null;
            return command;
        }

        void clearSignal() {
            signal = null;
        }

        void pop(Frame frame) {
            if (frame == null) return;
            if (frames.peek() == frame) {
                frames.pop();
            } else {
                frames.remove(frame);
            }
        }
    }

    private ScriptLoopControl() {
    }

    static String newId() {
        return Long.toString(NEXT_LOOP_ID.incrementAndGet());
    }

    static JsonObject marker(String event, String loopId) {
        JsonObject markerData = new JsonObject();
        markerData.addProperty("event", event);
        markerData.addProperty("id", loopId);
        JsonObject marker = new JsonObject();
        marker.add(MARKER_KEY, markerData);
        return marker;
    }

    static Marker readMarker(JsonElement action) {
        if (action == null || !action.isJsonObject()) return null;
        JsonElement value = action.getAsJsonObject().get(MARKER_KEY);
        if (value == null || !value.isJsonObject()) return null;
        JsonObject data = value.getAsJsonObject();
        JsonElement event = data.get("event");
        JsonElement id = data.get("id");
        if (event == null || id == null || !event.isJsonPrimitive() || !id.isJsonPrimitive()) return null;
        return new Marker(event.getAsString(), id.getAsString());
    }

    static int findMarker(JsonArray actions, int startIndex, String loopId, String event) {
        for (int index = Math.max(0, startIndex); index < actions.size(); index++) {
            Marker marker = readMarker(actions.get(index));
            if (marker != null && marker.loopId().equals(loopId) && marker.event().equals(event)) return index;
        }
        return -1;
    }
}