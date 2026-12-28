
using GameVault.Data;
using GameVault.Models;
using Microsoft.AspNetCore.Mvc;
using Microsoft.EntityFrameworkCore;

namespace GameVault.Controllers;

public class MyGamesController : Controller
{
    private readonly ApplicationDbContext _context;

    public MyGamesController(ApplicationDbContext context)
    {
        _context = context;
    }



    public async Task<IActionResult> Index(string? search, string sortBy = "recent", string sortDirection = "desc")
    {
        IQueryable<MyGame> query = _context.MyGames
            .Include(m => m.Game);

        if (!string.IsNullOrWhiteSpace(search))
        {
            query = query.Where(m =>
                EF.Functions.Like(m.Game.Name, $"%{search}%"));
        }

        query = ApplySort(query, sortBy, sortDirection);

        var myGames = await query.ToListAsync();

        ViewBag.SortBy = sortBy;
        ViewBag.SortDirection = sortDirection;
        ViewBag.Search = search;

        return View(myGames);
    }

    [HttpGet]
    public async Task<IActionResult> Search(string? search, string sortBy = "recent", string sortDirection = "desc")
    {
        IQueryable<MyGame> query = _context.MyGames.Include(m => m.Game);

        if (!string.IsNullOrWhiteSpace(search))
            query = query.Where(m => EF.Functions.Like(m.Game.Name, $"%{search}%"));

        query = ApplySort(query, sortBy, sortDirection);
        var myGames = await query.ToListAsync();
        return PartialView("_MyGamesList", myGames);
    }

    private static IQueryable<MyGame> ApplySort(IQueryable<MyGame> query, string sortBy, string sortDirection)
    {
        var descending = sortDirection != "asc";
        query = sortBy switch
        {
            "name" => descending ? query.OrderByDescending(m => m.Game.Name) : query.OrderBy(m => m.Game.Name),
            "rating" => descending ? query.OrderByDescending(m => m.MyRating) : query.OrderBy(m => m.MyRating),
            "release" => descending ? query.OrderByDescending(m => m.Game.ReleaseDate) : query.OrderBy(m => m.Game.ReleaseDate),
            "completion" => descending ? query.OrderByDescending(m => m.DateCompleted) : query.OrderBy(m => m.DateCompleted),
            _ => descending ? query.OrderByDescending(m => m.DateAdded) : query.OrderBy(m => m.DateAdded)
        };
        return query;
    }




    public async Task<IActionResult> Details(int id)
    {
        var myGame = await _context.MyGames
            .Include(m => m.Game)
            .FirstOrDefaultAsync(m => m.Id == id);

        if (myGame == null)
        {
            return NotFound();
        }

        return View(myGame);
    }


    [HttpGet]
    public async Task<IActionResult> Edit(int id)
    {
        var myGame = await _context.MyGames
            .Include(m => m.Game)
            .FirstOrDefaultAsync(m => m.Id == id);

        if (myGame == null)
        {
            return NotFound();
        }

        return View(myGame);
    }


    [HttpPost]
    [ValidateAntiForgeryToken]
    public async Task<IActionResult> Edit(int id, MyGame updatedGame)
    {
        var myGame = await _context.MyGames
            .FirstOrDefaultAsync(m => m.Id == id);

        if (myGame == null)
        {
            return NotFound();
        }

        myGame.MyRating = updatedGame.MyRating;
        myGame.CompletionPercentage = updatedGame.CompletionPercentage;
        myGame.Platform = updatedGame.Platform;
        myGame.DateCompleted = updatedGame.DateCompleted;
        myGame.PersonalNotes = updatedGame.PersonalNotes;

        await _context.SaveChangesAsync();

        TempData["Message"] = "Game details updated successfully!";

        return RedirectToAction(nameof(Details), new { id });
    }


    [HttpPost]
    [ValidateAntiForgeryToken]
    public async Task<IActionResult> Remove(int id)
    {
        var myGame = await _context.MyGames
            .FirstOrDefaultAsync(m => m.Id == id);

        if (myGame == null)
        {
            return NotFound();
        }

        _context.MyGames.Remove(myGame);

        await _context.SaveChangesAsync();

        TempData["Message"] = "Game removed from MyGames.";

        return RedirectToAction(nameof(Index));
    }



}
