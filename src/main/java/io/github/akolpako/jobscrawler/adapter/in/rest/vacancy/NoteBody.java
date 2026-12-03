package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.DecisionNote;
import java.time.Instant;

record NoteBody(Instant at, String text) {

    static NoteBody from(DecisionNote note) {
        return new NoteBody(note.at(), note.text());
    }
}
