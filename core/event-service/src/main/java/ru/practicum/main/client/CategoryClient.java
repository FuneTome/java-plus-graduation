package ru.practicum.main.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import ru.practicum.dto.CategoryDto;

import java.util.List;

@FeignClient(name = "category-service")
public interface CategoryClient {
    @GetMapping("/internal/categories/{catId}")
    CategoryDto getCategory(@PathVariable("catId") Long catId);

    @GetMapping("/internal/categories/by-ids")
    List<CategoryDto> getCategoriesByIds(@RequestParam("ids") List<Long> ids);
}
