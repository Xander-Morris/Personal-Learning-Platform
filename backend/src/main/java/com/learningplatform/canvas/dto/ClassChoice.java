package com.learningplatform.canvas.dto;

/** A class that was switched on or off by hand. */
public record ClassChoice(String canvasOrigin, String canvasId, boolean included) {}
