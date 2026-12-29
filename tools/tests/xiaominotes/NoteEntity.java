package com.miui.notes.storage.entity;

/** Minimal model of the vendor constructor reflected by NotesStore. */
public final class NoteEntity {
    public final Long id, deleted;
    public final String title, body;

    public NoteEntity(Long id, String title, String body, Long created, Long updated, Long parent,
                      String type, String tags, String audio, String legacy, Long folder, Long stick,
                      Boolean pinned, Long deleted, Integer deletionTag, String uuid, Boolean hidden,
                      Long alert, Integer widget, String syncId, String sha, String card, String transcript,
                      String sentences, String source, String derived, String doodle, String mpf,
                      String thumbnail, String files, Boolean missing, Boolean ai, Long call, String number,
                      Integer imported, String preview, String image, String mindmap, Integer theme,
                      String external, String podcast, String lrc, String path, String category,
                      Long duration, Integer status, Integer playState) {
        this.id = id;
        this.title = title;
        this.body = body;
        this.deleted = deleted;
    }
}
