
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



    public async Task<IActionResult> Index(string? search, string sortBy = "recent")
    {
        IQueryable<MyGame> query = _context.MyGames
            .Include(m => m.Game);

        if (!string.IsNullOrWhiteSpace(search))
        {
            query = query.Where(m =>
                EF.Functions.Like(m.Game.Name, $"%{search}%"));
        }

        query = sortBy switch
        {
            "name" => query.OrderBy(m => m.Game.Name),
            "rating" => query.OrderByDescending(m => m.MyRating),
            "release" => query.OrderByDescending(m => m.Game.ReleaseDate),
            _ => query.OrderByDescending(m => m.DateAdded)
        };

        var myGames = await query.ToListAsync();

        ViewBag.SortBy = sortBy;
        ViewBag.Search = search;

        return View(myGames);
    }

    [HttpGet]
    public async Task<IActionResult> Search(string? search, string sortBy = "recent")
    {
        IQueryable<MyGame> query = _context.MyGames
            .Include(m => m.Game);

        if (!string.IsNullOrWhiteSpace(search))
        {
            query = query.Where(m =>
                EF.Functions.Like(m.Game.Name, $"%{search}%"));
        }

        query = sortBy switch
        {
            "name" => query.OrderBy(m => m.Game.Name),
            "rating" => query.OrderByDescending(m => m.MyRating),
            "release" => query.OrderByDescending(m => m.Game.ReleaseDate),
            _ => query.OrderByDescending(m => m.DateAdded)
        };

        var myGames = await query.ToListAsync();

        return PartialView("_MyGamesList", myGames);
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
