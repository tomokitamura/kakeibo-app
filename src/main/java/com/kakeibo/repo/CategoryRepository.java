package com.kakeibo.repo;

import com.kakeibo.model.Category;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class CategoryRepository {

    public List<Category> listAll(Connection c) throws SQLException {
        var out = new ArrayList<Category>();
        try (var st = c.createStatement();
             var rs = st.executeQuery("SELECT id, name, sort_order FROM category ORDER BY sort_order, id")) {
            while (rs.next()) {
                out.add(new Category(rs.getInt("id"), rs.getString("name"), rs.getInt("sort_order")));
            }
        }
        return out;
    }
}
