package com.platform.admin.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.platform.admin.entity.Menu;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MenuMapper extends BaseMapper<Menu> {

    @Delete("DELETE FROM sys_role_menu WHERE menu_id = #{menuId}")
    int deleteMenuRoles(@Param("menuId") Long menuId);
}
