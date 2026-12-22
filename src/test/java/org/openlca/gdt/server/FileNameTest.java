package org.openlca.gdt.server;

import static org.junit.Assert.*;

import java.util.List;

import org.junit.Test;

public class FileNameTest {

	@Test
	public void testValidNames() {
		for (var name : List.of(
			"report.pdf", "my report (v1.2).pdf", "übersicht.txt", "..data")) {
			assertTrue(name, DataService.isPlainFileName(name));
		}
	}

	@Test
	public void testInvalidNames() {
		for (var name : List.of(
			".", "..", "../a.txt", "a/b.txt", "/a.txt", "..\\a.txt", "C:a.txt",
			"a\0.txt")) {
			assertFalse(name, DataService.isPlainFileName(name));
		}
	}
}
