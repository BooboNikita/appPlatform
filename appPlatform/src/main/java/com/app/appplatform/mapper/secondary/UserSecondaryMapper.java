package com.app.appplatform.mapper.secondary;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 副数据库用户信息 Mapper - 查询 xxg_idaas 数据库的 ei_user 表
 */
@Mapper
public interface UserSecondaryMapper {

    /**
     * 根据用户名查询用户昵称
     * 
     * @param username 用户名
     * @return 用户昵称，如果不存在返回 null
     */
    @Select("SELECT nick_name FROM ei_user WHERE login_name = #{username} LIMIT 1")
    String findNicknameByUsername(@Param("username") String username);

    /**
     * 根据昵称模糊查询用户名列表
     * 
     * @param nickname 用户昵称（模糊匹配）
     * @return 匹配的用户名列表，如果不存在返回空列表
     */
    @Select("SELECT login_name FROM ei_user WHERE nick_name LIKE CONCAT('%', #{nickname}, '%')")
    List<String> findUsernamesByNickname(@Param("nickname") String nickname);

    /**
     * 根据用户名查询用户信息（可扩展其他字段）
     *
     * @param username 用户名
     * @return 用户信息映射
     */
    @Select("SELECT nick_name, email, phone FROM ei_user WHERE login_name = #{username} LIMIT 1")
    Map<String, Object> findUserInfoByUsername(@Param("username") String username);

    /**
     * 批量查询用户昵称（用于性能优化）
     *
     * @param usernames 用户名列表
     * @return 用户名到昵称的映射
     */
    @Select("<script>" +
            "SELECT login_name as username, nick_name as nickname FROM ei_user WHERE login_name IN " +
            "<foreach collection='usernames' item='username' open='(' separator=',' close=')'>" +
            "#{username}" +
            "</foreach>" +
            "</script>")
    List<Map<String, Object>> findNicknamesByUsernames(@Param("usernames") List<String> usernames);

    /**
     * 按昵称批量反查用户名
     *
     * @param nicknames 昵称列表
     * @return 昵称到用户名的映射
     */
    @Select("<script>" +
            "SELECT login_name as username, nick_name as nickname FROM ei_user WHERE nick_name IN " +
            "<foreach collection='nicknames' item='nickname' open='(' separator=',' close=')'>" +
            "#{nickname}" +
            "</foreach>" +
            "</script>")
    List<Map<String, Object>> findUsernamesByNicknames(@Param("nicknames") List<String> nicknames);
}
