package com.neuralknights.parakh.catalog;

import com.neuralknights.parakh.catalog.CatalogDtos.ProcedureDto;
import com.neuralknights.parakh.catalog.CatalogDtos.SpecialtyDto;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Read-only repository for specialties and procedures catalog lookups. */
@Repository
public class CatalogRepository {

    private final JdbcTemplate db;

    public CatalogRepository(JdbcTemplate db) {
        this.db = db;
    }

    public List<SpecialtyDto> findAllSpecialties() {
        return db.query("""
                SELECT code, name_en, name_hi
                FROM specialties
                ORDER BY code ASC
                """, (rs, n) -> new SpecialtyDto(
                rs.getString("code"),
                rs.getString("name_en"),
                rs.getString("name_hi")
        ));
    }

    public List<ProcedureDto> findProcedures(String specialty, String query) {
        StringBuilder sql = new StringBuilder("""
                SELECT p.code, p.name_en, p.name_hi, s.code AS specialty, p.type, p.typical_stay_days
                FROM procedures p
                LEFT JOIN specialties s ON s.id = p.specialty_id
                WHERE 1=1
                """);
        List<Object> args = new ArrayList<>();

        if (specialty != null) {
            sql.append(" AND UPPER(s.code) = ?");
            args.add(specialty);
        }
        if (query != null) {
            String like = "%" + escapeLike(query.toLowerCase(Locale.ROOT)) + "%";
            sql.append("""
                     AND (LOWER(p.code) LIKE ? ESCAPE '\\'
                          OR LOWER(p.name_en) LIKE ? ESCAPE '\\'
                          OR LOWER(p.name_hi) LIKE ? ESCAPE '\\')
                    """);
            args.add(like);
            args.add(like);
            args.add(like);
        }

        sql.append(" ORDER BY p.code ASC");
        return db.query(sql.toString(), (rs, n) -> new ProcedureDto(
                rs.getString("code"),
                rs.getString("name_en"),
                rs.getString("name_hi"),
                rs.getString("specialty"),
                rs.getString("type"),
                rs.getInt("typical_stay_days")
        ), args.toArray());
    }

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
