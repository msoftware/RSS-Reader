package de.example.reader.web.dto;

import de.example.reader.domain.SaveFolder;

public record SaveFolderDto(Long id, String name, int position, long articleCount) {

    public static SaveFolderDto of(SaveFolder folder, long articleCount) {
        return new SaveFolderDto(folder.getId(), folder.getName(), folder.getPosition(), articleCount);
    }
}
