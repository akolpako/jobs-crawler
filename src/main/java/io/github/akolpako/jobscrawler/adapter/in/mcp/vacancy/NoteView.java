package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.DecisionNote;
import java.time.Instant;

record NoteView(Instant at, String text) {

    static NoteView from(DecisionNote note) {
        return new NoteView(note.at(), note.text());
    }
}
