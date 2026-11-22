<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8"%>
<%@ page import="com.protrack.model.User" %>
<%@ page import="com.protrack.model.Role" %>
<%
    User currentUser = (User) session.getAttribute("currentUser");
    String appName = (String) application.getAttribute("app_name");
    if (appName == null) {
        appName = new com.protrack.service.SettingsService().getSetting("app_name", "ProTrack Enterprise");
        application.setAttribute("app_name", appName);
    }
    String escapedAppName = com.protrack.util.ValidationUtil.escapeXml(appName);
    String pageTitle = (String) request.getAttribute("pageTitle");
    String escapedPageTitle = pageTitle != null ? com.protrack.util.ValidationUtil.escapeXml(pageTitle) : null;
%>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title><%= escapedPageTitle != null ? escapedPageTitle + " | " + escapedAppName : escapedAppName %></title>
    
    <!-- CSRF & Application Context Meta Tags -->
    <% if (session != null) { %>
    <meta name="csrf-token" content="<%= com.protrack.util.CSRFTokenUtil.getToken(session) %>">
    <% } %>
    <meta name="context-path" content="<%= request.getContextPath() %>">
    
    <!-- Google Fonts: Inter -->
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
    <link href="https://fonts.googleapis.com/css2?family=Inter:wght@300;400;500;600;700&display=swap" rel="stylesheet" integrity="sha384-cmj3JhQ6PRbUDt5man3nVqHXcMSvk16BQ1IsZTxTRYPLrlQTshDfe/2KAnfDExPB" crossorigin="anonymous">
    
    <!-- Bootstrap 5 CSS -->
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css" rel="stylesheet" integrity="sha384-QWTKZyjpPEjISv5WaRU9OFeRpok6YctnYmDr5pNlyT2bRjXh0JMhjY6hW+ALEwIH" crossorigin="anonymous">
    
    <!-- Bootstrap Icons -->
    <link href="https://cdn.jsdelivr.net/npm/bootstrap-icons@1.11.3/font/bootstrap-icons.min.css" rel="stylesheet" integrity="sha384-XGjxtQfXaH2tnPFa9x+ruJTuLE3Aa6LhHSWRr1XeTyhezb4abCG4ccI5AkVDxqC+" crossorigin="anonymous">
    
    <!-- Custom ProTrack SaaS Design Stylesheet -->
    <link rel="stylesheet" href="<%= request.getContextPath() %>/assets/css/style.css">
    
    <!-- Chart.js for Performance Analytics -->
    <script src="https://cdn.jsdelivr.net/npm/chart.js@4.4.1/dist/chart.umd.min.js" integrity="sha384-9nhczxUqK87bcKHh20fSQcTGD4qq5GhayNYSYWqwBkINBhOfQLg/P5HG5lF1urn4" crossorigin="anonymous"></script>
</head>
<body>
<div class="app-wrapper">
