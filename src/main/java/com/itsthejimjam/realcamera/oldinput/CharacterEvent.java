package com.itsthejimjam.realcamera.oldinput;

public record CharacterEvent(int codepoint) {
	public String codepointAsString() {
		return Character.toString(codepoint);
	}
}
