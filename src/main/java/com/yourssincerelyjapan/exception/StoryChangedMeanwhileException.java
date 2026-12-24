package com.yourssincerelyjapan.exception;

/** Somebody saved the story after the editor was opened. Saving now would undo their changes without a word. */
public class StoryChangedMeanwhileException extends RuntimeException {

    public StoryChangedMeanwhileException(Long id) {
        super("Story " + id + " was changed while it was being edited");
    }
}
