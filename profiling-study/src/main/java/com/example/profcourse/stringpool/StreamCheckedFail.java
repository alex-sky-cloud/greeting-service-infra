package com.example.profcourse.stringpool;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

public class StreamCheckedFail {

        public static void main(String[] args) {
            List<Path> files = List.of(Path.of("config.txt"));
            List<String> texts = files.stream()
                    .map(path -> {
                        try {
                            return Files.readString(path);
                        } catch (IOException e) {
                            throw new UncheckedIOException("не удалось прочитать " + path, e);
                        }
                    })
                    .toList();
        }

}
